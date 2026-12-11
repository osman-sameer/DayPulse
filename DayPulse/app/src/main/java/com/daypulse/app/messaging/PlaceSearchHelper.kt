/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.content.Context
import android.content.Intent
import android.location.Address
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import com.daypulse.app.data.model.MeshProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

data class PlaceSearchResult(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val suggestedCategory: String = "Meetup",
    val source: String = ""
)

/**
 * Multi-source Place & Address Search + Reverse Geocoding + Google Maps Link Resolver:
 * - Zero API keys, zero billing required.
 * - Combines Android's built-in Geocoder (Google Maps geocoding backend on Android devices),
 *   Photon/Komoot fast POI autocomplete, and OpenStreetMap Nominatim fallback.
 * - Parses pasted Google Maps share links (including maps.app.goo.gl shortlinks), geo: URIs,
 *   and raw coordinates into exact map markers with human-readable place names & street addresses.
 */
object PlaceSearchHelper {

    private const val USER_AGENT = "DayPulseAndroid/2.6 (local-e2ee-planner)"
    private val COORD_PAIR_REGEX = Regex("""^\s*(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})\s*$""")
    private val BANG_3D_4D_REGEX = Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""")
    private val AT_COORDS_REGEX = Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""")
    private val PLACE_SLUG_REGEX = Regex("""/maps/place/([^/?@]+)""")
    private val Q_COORDS_REGEX = Regex("""[?&](?:q|ll|destination)=(-?\d{1,2}\.\d+)(?:,|%2C)(-?\d{1,3}\.\d+)(?:\(([^)]+)\))?""")
    private val GEO_URI_REGEX = Regex("""geo:(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)(?:\?q=([^&]+))?""")
    private val MAPS_TEXT_Q_REGEX = Regex("""[?&](?:q|query)=([^&]+)""")

    fun isShortGoogleMapsUrl(raw: String): Boolean {
        val t = raw.trim().lowercase(Locale.US)
        return t.contains("maps.app.goo.gl/") || t.contains("goo.gl/maps/") || t.contains("g.co/kgs/")
    }

    /**
     * Pure-Kotlin parser for Google Maps URLs, geo: URIs, or raw "lat, lng" strings.
     * Prefers Google Maps `!3d<lat>!4d<lng>` exact pin coordinates over `@<lat>,<lng>` viewport center.
     */
    fun parseGoogleMapsUrlOrCoordinates(raw: String): PlaceSearchResult? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        // 1. Raw "lat, lng"
        COORD_PAIR_REGEX.matchEntire(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null && lat in -85.0..85.0 && lng in -180.0..180.0) {
                return PlaceSearchResult(
                    name = "Pinned Coordinates",
                    address = MeshProtocol.formatCoordinates(lat, lng),
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = "Meetup",
                    source = "Coords"
                )
            }
        }

        // Extract human-readable place name from `/maps/place/Place+Name/` if present
        val slugName = PLACE_SLUG_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { slug ->
            runCatching { URLDecoder.decode(slug.replace('+', ' '), "UTF-8") }.getOrDefault(slug).trim()
        }.orEmpty()

        // 2. Exact Google Maps pin `!3d<lat>!4d<lng>`
        BANG_3D_4D_REGEX.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null && lat in -85.0..85.0 && lng in -180.0..180.0) {
                val placeName = slugName.ifBlank { "Google Maps Pin" }
                return PlaceSearchResult(
                    name = placeName,
                    address = MeshProtocol.formatCoordinates(lat, lng),
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = suggestTripCategory(placeName),
                    source = "Google Maps"
                )
            }
        }

        // 3. `?q=lat,lng(Label)` or `?ll=lat,lng`
        Q_COORDS_REGEX.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            val rawLabel = m.groupValues.getOrNull(3).orEmpty()
            val decodedLabel = runCatching { URLDecoder.decode(rawLabel.replace('+', ' '), "UTF-8") }.getOrDefault(rawLabel).trim()
            if (lat != null && lng != null && lat in -85.0..85.0 && lng in -180.0..180.0) {
                val placeName = decodedLabel.ifBlank { slugName.ifBlank { "Google Maps Pin" } }
                return PlaceSearchResult(
                    name = placeName,
                    address = MeshProtocol.formatCoordinates(lat, lng),
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = suggestTripCategory(placeName),
                    source = "Google Maps"
                )
            }
        }

        // 4. Google Maps viewport `@lat,lng,zoom`
        AT_COORDS_REGEX.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null && lat in -85.0..85.0 && lng in -180.0..180.0) {
                val placeName = slugName.ifBlank { "Google Maps Location" }
                return PlaceSearchResult(
                    name = placeName,
                    address = MeshProtocol.formatCoordinates(lat, lng),
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = suggestTripCategory(placeName),
                    source = "Google Maps"
                )
            }
        }

        // 5. `geo:lat,lng?q=...`
        GEO_URI_REGEX.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            val rawQ = m.groupValues.getOrNull(3).orEmpty()
            val decodedQ = runCatching { URLDecoder.decode(rawQ.replace('+', ' '), "UTF-8") }.getOrDefault(rawQ)
            val label = decodedQ.substringAfter('(', "").substringBefore(')', "").trim()
                .ifBlank { if (decodedQ.contains(',')) "Shared Location" else decodedQ.trim() }
            if (lat != null && lng != null && lat in -85.0..85.0 && lng in -180.0..180.0) {
                return PlaceSearchResult(
                    name = label.ifBlank { "Shared Location" },
                    address = MeshProtocol.formatCoordinates(lat, lng),
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = suggestTripCategory(label),
                    source = "Maps Link"
                )
            }
        }

        return null
    }

    /**
     * Extracts a searchable text query from a Google Maps URL that has `?q=Some+Place` without numeric coords.
     */
    fun extractSearchQueryFromMapsUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (!trimmed.contains("google.com/maps", ignoreCase = true) && !trimmed.contains("maps.google.", ignoreCase = true)) {
            return null
        }
        PLACE_SLUG_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { slug ->
            val decoded = runCatching { URLDecoder.decode(slug.replace('+', ' '), "UTF-8") }.getOrDefault(slug).trim()
            if (decoded.isNotBlank()) return decoded
        }
        MAPS_TEXT_Q_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { q ->
            val decoded = runCatching { URLDecoder.decode(q.replace('+', ' '), "UTF-8") }.getOrDefault(q).trim()
            if (decoded.isNotBlank()) return decoded
        }
        return null
    }

    fun suggestTripCategory(hint: String): String {
        val lower = hint.lowercase(Locale.US)
        return when {
            listOf("hotel", "motel", "inn", "resort", "hostel", "airbnb", "cabin", "camp", "lodge", "suite", "stay")
                .any { lower.contains(it) } -> "Stay"
            listOf("restaurant", "cafe", "coffee", "bistro", "bakery", "pizza", "burger", "sushi", "bar", "pub", "diner", "grill", "kitchen", "taco", "ramen", "food", "starbucks", "mcdonald")
                .any { lower.contains(it) } -> "Food"
            listOf("parking", "garage", "lot ", "park & ride", "valet")
                .any { lower.contains(it) } -> "Parking"
            listOf("park", "beach", "museum", "trail", "zoo", "aquarium", "garden", "monument", "pier", "bridge", "tower", "lake", "falls", "canyon", "viewpoint", "vista", "lookout", "gallery", "theater", "stadium")
                .any { lower.contains(it) } -> "Attraction"
            else -> "Meetup"
        }
    }

    /**
     * Full hybrid place & address search:
     * 1. Parses pasted Google Maps links (including expanding `maps.app.goo.gl` shortlinks) & coordinates.
     * 2. Runs Android native Geocoder (Google Maps backend) + Photon POI autocomplete in parallel.
     * 3. Falls back to OpenStreetMap Nominatim if needed, then merges & deduplicates results.
     */
    suspend fun searchPlaces(
        context: Context,
        rawQuery: String,
        biasLat: Double? = null,
        biasLng: Double? = null
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        var query = rawQuery.trim()
        if (query.length < 2) return@withContext emptyList()

        // If the user pasted a share snippet containing a URL (e.g. "Ferry Building https://maps.app.goo.gl/xyz"), extract URL
        val embeddedUrl = Regex("""https?://\S+""").find(query)?.value
        if (embeddedUrl != null) {
            val resolvedUrl = if (isShortGoogleMapsUrl(embeddedUrl)) {
                expandShortUrl(embeddedUrl) ?: embeddedUrl
            } else {
                embeddedUrl
            }
            parseGoogleMapsUrlOrCoordinates(resolvedUrl)?.let { parsed ->
                // Enrich coordinates with a real street address via reverse geocode!
                val rev = reverseGeocode(context, parsed.latitude, parsed.longitude)
                val enriched = if (rev != null) {
                    parsed.copy(
                        name = if (parsed.name == "Google Maps Pin" || parsed.name == "Google Maps Location") rev.name else parsed.name,
                        address = rev.address.ifBlank { parsed.address }
                    )
                } else parsed
                return@withContext listOf(enriched)
            }
            extractSearchQueryFromMapsUrl(resolvedUrl)?.let { extracted ->
                query = extracted
            }
        } else {
            parseGoogleMapsUrlOrCoordinates(query)?.let { parsed ->
                val rev = reverseGeocode(context, parsed.latitude, parsed.longitude)
                val enriched = if (rev != null) {
                    parsed.copy(
                        name = if (parsed.name == "Pinned Coordinates") rev.name else parsed.name,
                        address = rev.address.ifBlank { parsed.address }
                    )
                } else parsed
                return@withContext listOf(enriched)
            }
        }

        val (googleResults, photonResults) = coroutineScope {
            val gDeferred = async {
                withTimeoutOrNull(4_000L) { queryAndroidGeocoder(context, query) }.orEmpty()
            }
            val pDeferred = async {
                withTimeoutOrNull(4_500L) { queryPhoton(query, biasLat, biasLng) }.orEmpty()
            }
            gDeferred.await() to pDeferred.await()
        }

        val combined = mutableListOf<PlaceSearchResult>()
        // Interleave Google Geocoder + Photon so both exact addresses and rich POIs surface at the top
        val maxLen = maxOf(googleResults.size, photonResults.size)
        for (i in 0 until maxLen) {
            if (i < photonResults.size) combined += photonResults[i]
            if (i < googleResults.size) combined += googleResults[i]
        }

        if (combined.isEmpty()) {
            val nomResults = withTimeoutOrNull(5_000L) { queryNominatim(query) }.orEmpty()
            combined += nomResults
        }

        // Deduplicate places within 35 meters of each other
        val deduped = mutableListOf<PlaceSearchResult>()
        for (item in combined) {
            val duplicate = deduped.any { existing ->
                MeshProtocol.haversineKm(existing.latitude, existing.longitude, item.latitude, item.longitude) < 0.035
            }
            if (!duplicate) {
                deduped += item
                if (deduped.size >= 8) break
            }
        }
        deduped
    }

    /**
     * Reverse-geocodes coordinates into a readable place name + street address so manually dropped pins
     * always tell the user what location they tapped.
     */
    suspend fun reverseGeocode(
        context: Context,
        lat: Double,
        lng: Double
    ): PlaceSearchResult? = withContext(Dispatchers.IO) {
        val fromAndroid = withTimeoutOrNull(3_000L) { reverseAndroidGeocoder(context, lat, lng) }
        if (fromAndroid != null) return@withContext fromAndroid
        withTimeoutOrNull(4_000L) { reverseNominatim(lat, lng) }
    }

    fun openSearchInGoogleMaps(context: Context, query: String) {
        val encoded = runCatching { URLEncoder.encode(query.trim(), "UTF-8") }.getOrDefault("")
        val uri = if (encoded.isNotBlank()) {
            Uri.parse("geo:0,0?q=$encoded")
        } else {
            Uri.parse("https://maps.google.com/")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val web = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(web) }
        }
    }

    private fun expandShortUrl(shortUrl: String): String? = runCatching {
        var current = shortUrl
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    current = if (loc.startsWith("http", ignoreCase = true)) loc else URL(URL(current), loc).toString()
                    if (parseGoogleMapsUrlOrCoordinates(current) != null) return@runCatching current
                } else {
                    return@runCatching current
                }
            } finally {
                conn.disconnect()
            }
        }
        current
    }.getOrNull()

    private suspend fun queryAndroidGeocoder(context: Context, query: String): List<PlaceSearchResult> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocationName(query, 6) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(emptyList())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocationName(query, 6).orEmpty() }.getOrDefault(emptyList())
        }
        return addresses.mapNotNull { addr -> addressToResult(addr, source = "Google") }
    }

    private suspend fun reverseAndroidGeocoder(context: Context, lat: Double, lng: Double): PlaceSearchResult? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(lat, lng, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(emptyList())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(lat, lng, 1).orEmpty() }.getOrDefault(emptyList())
        }
        return addresses.firstOrNull()?.let { addressToResult(it, source = "Google") }
    }

    private fun addressToResult(addr: Address, source: String): PlaceSearchResult? {
        if (!addr.hasLatitude() || !addr.hasLongitude()) return null
        val fullLine = (0..addr.maxAddressLineIndex)
            .mapNotNull { idx -> addr.getAddressLine(idx)?.takeIf { it.isNotBlank() } }
            .joinToString(", ")
        val street = listOfNotNull(addr.subThoroughfare, addr.thoroughfare).joinToString(" ").trim()
        val feature = addr.featureName?.trim().orEmpty()
        val title = when {
            feature.isNotBlank() && !feature.all { it.isDigit() || it == '-' } && feature != addr.subThoroughfare -> feature
            street.isNotBlank() -> street
            !addr.locality.isNullOrBlank() -> addr.locality
            fullLine.isNotBlank() -> fullLine.substringBefore(',').trim()
            else -> "Location"
        }
        val subtitle = fullLine.ifBlank {
            listOfNotNull(street.takeIf { it.isNotBlank() }, addr.locality, addr.adminArea, addr.countryName)
                .joinToString(", ")
        }
        return PlaceSearchResult(
            name = title,
            address = subtitle,
            latitude = addr.latitude,
            longitude = addr.longitude,
            suggestedCategory = suggestTripCategory("$title $subtitle"),
            source = source
        )
    }

    private fun queryPhoton(query: String, biasLat: Double?, biasLng: Double?): List<PlaceSearchResult> = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val bias = if (biasLat != null && biasLng != null) "&lat=$biasLat&lon=$biasLng" else ""
        val url = URL("https://photon.komoot.io/api/?q=$enc&limit=6$bias")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching emptyList()
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val features = JSONObject(text).optJSONArray("features") ?: return@runCatching emptyList()
            val results = mutableListOf<PlaceSearchResult>()
            for (i in 0 until features.length()) {
                val feat = features.optJSONObject(i) ?: continue
                val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lng = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (lat.isNaN() || lng.isNaN()) continue
                val props = feat.optJSONObject("properties") ?: JSONObject()
                val rawName = props.optString("name").trim()
                val street = listOf(props.optString("housenumber").trim(), props.optString("street").trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val city = props.optString("city").ifBlank { props.optString("locality") }.trim()
                val state = props.optString("state").trim()
                val country = props.optString("country").trim()
                val osmVal = props.optString("osm_value").trim()
                val title = rawName.ifBlank { street.ifBlank { city.ifBlank { "Location" } } }
                val addressParts = listOf(street, city, state, country).filter { it.isNotBlank() }.distinct()
                val address = addressParts.joinToString(", ").ifBlank { MeshProtocol.formatCoordinates(lat, lng) }
                results += PlaceSearchResult(
                    name = title,
                    address = address,
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = suggestTripCategory("$title $osmVal $address"),
                    source = "Maps"
                )
            }
            results
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(emptyList())

    private fun queryNominatim(query: String): List<PlaceSearchResult> = runCatching {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = URL("https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=6&q=$enc")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_500
            readTimeout = 4_500
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching emptyList()
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            val results = mutableListOf<PlaceSearchResult>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lng = obj.optString("lon").toDoubleOrNull() ?: continue
                val displayName = obj.optString("display_name").trim()
                val name = obj.optString("name").trim().ifBlank { displayName.substringBefore(',').trim() }
                val typeHint = "${obj.optString("category")} ${obj.optString("type")}"
                results += PlaceSearchResult(
                    name = name.ifBlank { "Location" },
                    address = displayName.ifBlank { MeshProtocol.formatCoordinates(lat, lng) },
                    latitude = lat,
                    longitude = lng,
                    suggestedCategory = suggestTripCategory("$name $typeHint"),
                    source = "OSM"
                )
            }
            results
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(emptyList())

    private fun reverseNominatim(lat: Double, lng: Double): PlaceSearchResult? = runCatching {
        val url = URL("https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lng")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(text)
            val displayName = obj.optString("display_name").trim()
            if (displayName.isBlank()) return@runCatching null
            val name = obj.optString("name").trim().ifBlank { displayName.substringBefore(',').trim() }
            PlaceSearchResult(
                name = name.ifBlank { "Pinned Location" },
                address = displayName,
                latitude = lat,
                longitude = lng,
                suggestedCategory = suggestTripCategory("$name ${obj.optString("type")}"),
                source = "OSM"
            )
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
