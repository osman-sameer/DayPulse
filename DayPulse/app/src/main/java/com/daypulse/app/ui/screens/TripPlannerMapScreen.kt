/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.local.ChatGroupEntity
import com.daypulse.app.data.local.GroupMessageEntity
import com.daypulse.app.data.model.ActiveLiveLocationShare
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.data.model.TripPlanPayload
import com.daypulse.app.data.model.TripStop
import com.daypulse.app.data.model.TripStopMedia
import com.daypulse.app.messaging.DeviceLocationHelper
import com.daypulse.app.messaging.PlaceSearchHelper
import com.daypulse.app.messaging.PlaceSearchResult
import com.daypulse.app.ui.components.BuiltInImageViewerDialog
import com.daypulse.app.ui.components.InteractiveOsmMapView
import com.daypulse.app.ui.components.MapPinMarker
import com.daypulse.app.ui.components.TripStopDetailDialog
import com.daypulse.app.ui.components.openCoordinatesInExternalMaps
import com.daypulse.app.ui.components.rememberTripMediaBitmap
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private fun categoryColorArgb(category: String): Int = when (category.lowercase()) {
    "meetup" -> 0xFF3B5BDB.toInt()
    "stay" -> 0xFF7950F2.toInt()
    "food" -> 0xFFF59F00.toInt()
    "attraction" -> 0xFF0CA678.toInt()
    "parking" -> 0xFF0EA5E9.toInt()
    else -> 0xFF3B5BDB.toInt()
}

private data class PendingTripStopDraft(
    val latitude: Double,
    val longitude: Double,
    val prefillName: String = "",
    val prefillAddress: String = "",
    val prefillCategory: String = "Meetup",
    val needsReverseGeocode: Boolean = false
)

/**
 * Collaborative Group Trip Planner Map Screen:
 * - Place & address search bar (Google Android Geocoder + Photon + OSM Nominatim + Google Maps link paste)
 * - Interactive OpenStreetMap view displaying clickable numbered Trip Stops connected by a route polyline
 * - Tapping any marker pin on the map OR any stop card opens the Collaborative Quick-View & Editor
 *   where ANY group member can edit details, schedule times, add multi-author notes, attach links & photos/media
 * - Displays active Live Member Locations directly on the trip map
 * - Syncs every change E2EE across all group members & posts rich Trip Plan cards to Group Chat
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripPlannerMapScreen(
    group: ChatGroupEntity,
    groupMessages: List<GroupMessageEntity>,
    myActiveLiveShare: ActiveLiveLocationShare?,
    myDisplayName: String,
    onBack: () -> Unit,
    onSaveTripPlan: (updatedPlan: TripPlanPayload, shareCardToChat: Boolean) -> Unit,
    onStartLiveLocationOnTrip: (label: String, durationMin: Int, lat: Double, lng: Double) -> Unit,
    onStopLiveLocationOnTrip: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val tripPlan = remember(group.tripPlanJson, group.name) { group.tripPlan }

    var centerLat by remember {
        mutableDoubleStateOf(tripPlan.stops.firstOrNull()?.latitude ?: myActiveLiveShare?.lastLat ?: 37.7749)
    }
    var centerLng by remember {
        mutableDoubleStateOf(tripPlan.stops.firstOrNull()?.longitude ?: myActiveLiveShare?.lastLng ?: -122.4194)
    }
    var focusZoom by remember { mutableStateOf<Double?>(null) }

    // Location & Address Search state
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }
    var searchHint by remember { mutableStateOf<String?>(null) }
    var selectedSearchPlace by remember { mutableStateOf<PlaceSearchResult?>(null) }

    // Collaborative editing modals
    var pendingStopDraft by remember { mutableStateOf<PendingTripStopDraft?>(null) }
    var editingStopId by remember { mutableStateOf<String?>(null) }
    var quickViewMedia by remember { mutableStateOf<Pair<TripStopMedia, String>?>(null) }
    var showEditTripDetailsDialog by remember { mutableStateOf(false) }

    fun executePlaceSearch(queryText: String) {
        val clean = queryText.trim()
        if (clean.length < 2) {
            searchResults = emptyList()
            searchHint = null
            return
        }
        scope.launch {
            isSearching = true
            searchHint = null
            val results = PlaceSearchHelper.searchPlaces(
                context = context,
                rawQuery = clean,
                biasLat = centerLat,
                biasLng = centerLng
            )
            isSearching = false
            searchResults = results
            if (results.isEmpty()) {
                searchHint = "No matches found. Try a street address, city, landmark, or paste a Google Maps link."
            } else if (results.size == 1 && (clean.contains("http", ignoreCase = true) || clean.contains(","))) {
                val exact = results.first()
                selectedSearchPlace = exact
                centerLat = exact.latitude
                centerLng = exact.longitude
                focusZoom = 15.8
                searchResults = emptyList()
                keyboard?.hide()
            }
        }
    }

    LaunchedEffect(searchQuery) {
        val clean = searchQuery.trim()
        if (clean.length < 3) {
            searchResults = emptyList()
            searchHint = null
            isSearching = false
            return@LaunchedEffect
        }
        delay(450L)
        isSearching = true
        searchHint = null
        val results = PlaceSearchHelper.searchPlaces(
            context = context,
            rawQuery = clean,
            biasLat = centerLat,
            biasLng = centerLng
        )
        isSearching = false
        searchResults = results
        if (results.isEmpty()) {
            searchHint = "No matches found for \"$clean\""
        }
    }

    // Active live locations shared in this group chat by any member
    val liveMemberMarkers = remember(groupMessages, myActiveLiveShare) {
        val now = System.currentTimeMillis()
        val latestBySender = linkedMapOf<String, MapPinMarker>()
        groupMessages
            .filter { it.messageType == ChatMessageType.SHARED_LOCATION }
            .forEach { msg ->
                val loc = MeshProtocol.decodeSharedLocation(msg.payloadJson) ?: return@forEach
                if (loc.isCurrentlyLive(now)) {
                    latestBySender[msg.senderId] = MapPinMarker(
                        id = "live_${msg.senderId}",
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        label = "🔴 ${msg.senderName}",
                        badgeText = "●",
                        colorArgb = 0xFFEF4444.toInt(),
                        isLive = true
                    )
                }
            }
        latestBySender.values.toList()
    }

    val stopMarkers = remember(tripPlan.stops) {
        tripPlan.stops.mapIndexed { idx, stop ->
            MapPinMarker(
                id = stop.id,
                latitude = stop.latitude,
                longitude = stop.longitude,
                label = "${idx + 1}. ${stop.name}",
                badgeText = "${idx + 1}",
                colorArgb = categoryColorArgb(stop.category),
                isLive = false
            )
        }
    }

    val previewSearchMarker = remember(selectedSearchPlace) {
        selectedSearchPlace?.let { place ->
            listOf(
                MapPinMarker(
                    id = "search_preview",
                    latitude = place.latitude,
                    longitude = place.longitude,
                    label = place.name,
                    badgeText = "★",
                    colorArgb = 0xFFE64980.toInt(),
                    isLive = false
                )
            )
        }.orEmpty()
    }

    val allMarkers = remember(stopMarkers, liveMemberMarkers, previewSearchMarker) {
        stopMarkers + liveMemberMarkers + previewSearchMarker
    }
    val routeCoords = remember(tripPlan.stops) { tripPlan.stops.map { it.latitude to it.longitude } }
    val totalKm = remember(tripPlan.stops) { MeshProtocol.totalTripDistanceKm(tripPlan.stops) }

    fun centerOnGps(alsoStartLive: Boolean = false) {
        scope.launch {
            val coords = DeviceLocationHelper.getFreshOrLastLocation(context)
            if (coords != null) {
                centerLat = coords.first
                centerLng = coords.second
                focusZoom = 15.0
                if (alsoStartLive) {
                    onStartLiveLocationOnTrip("${tripPlan.tripTitle} Live", 60, coords.first, coords.second)
                }
            }
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it } || DeviceLocationHelper.hasLocationPermission(context)) {
            centerOnGps(alsoStartLive = false)
        }
    }

    LaunchedEffect(Unit) {
        if (tripPlan.stops.isEmpty() && DeviceLocationHelper.hasLocationPermission(context)) {
            centerOnGps(alsoStartLive = false)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to group")
                    }
                },
                title = {
                    Column(modifier = Modifier.clickable { showEditTripDetailsDialog = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = tripPlan.tripTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Filled.Edit, contentDescription = "Edit trip details", modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = buildString {
                                append("${tripPlan.stops.size} stop${if (tripPlan.stops.size == 1) "" else "s"}")
                                if (tripPlan.stops.size >= 2) append(" • ${MeshProtocol.formatDistance(totalKm)}")
                                if (tripPlan.tripDateText.isNotBlank()) append(" • ${tripPlan.tripDateText}")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TealActive
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { onSaveTripPlan(tripPlan, true) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Share", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Place / Address Search Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search place, address, or Google Maps link...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search locations",
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .padding(end = 4.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        searchResults = emptyList()
                                        searchHint = null
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            executePlaceSearch(searchQuery)
                        }
                    ),
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = { PlaceSearchHelper.openSearchInGoogleMaps(context, searchQuery) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.height(52.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Browse in Google Maps",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Maps",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Live Search Results Dropdown
            if (searchResults.isNotEmpty() || searchHint != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    if (searchResults.isEmpty() && searchHint != null) {
                        Text(
                            text = searchHint!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                        ) {
                            items(searchResults) { res ->
                                val distKm = MeshProtocol.haversineKm(centerLat, centerLng, res.latitude, res.longitude)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedSearchPlace = res
                                            centerLat = res.latitude
                                            centerLng = res.longitude
                                            focusZoom = 15.8
                                            searchResults = emptyList()
                                            searchHint = null
                                            keyboard?.hide()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = Color(categoryColorArgb(res.suggestedCategory)),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = res.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = res.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (distKm < 500.0) MeshProtocol.formatDistance(distKm).substringBefore(" (") else res.source,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TealActive,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (res.source.isNotBlank()) {
                                            Text(
                                                text = res.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            // Interactive Trip Map Canvas (clickable pins + tap empty map to add stop)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                InteractiveOsmMapView(
                    centerLat = centerLat,
                    centerLng = centerLng,
                    initialZoom = if (tripPlan.stops.size >= 2) 12.0 else 14.0,
                    focusZoom = focusZoom,
                    markers = allMarkers,
                    routePolyline = routeCoords,
                    onRequestMyLocation = {
                        if (DeviceLocationHelper.hasLocationPermission(context)) {
                            centerOnGps(alsoStartLive = false)
                        } else {
                            locPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onTapMarker = { marker ->
                        when {
                            marker.id == "search_preview" && selectedSearchPlace != null -> {
                                val found = selectedSearchPlace!!
                                pendingStopDraft = PendingTripStopDraft(
                                    latitude = found.latitude,
                                    longitude = found.longitude,
                                    prefillName = found.name,
                                    prefillAddress = found.address,
                                    prefillCategory = found.suggestedCategory,
                                    needsReverseGeocode = false
                                )
                            }
                            tripPlan.stops.any { it.id == marker.id } -> {
                                editingStopId = marker.id
                            }
                        }
                    },
                    onTapCoordinate = { lat, lng ->
                        selectedSearchPlace = null
                        pendingStopDraft = PendingTripStopDraft(
                            latitude = lat,
                            longitude = lng,
                            needsReverseGeocode = true
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = "Tap a pin to view/edit • Tap map to add stop",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            // Selected Search Place Confirmation Banner
            selectedSearchPlace?.let { found ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = Color(0xFFE64980),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = found.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = found.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                pendingStopDraft = PendingTripStopDraft(
                                    latitude = found.latitude,
                                    longitude = found.longitude,
                                    prefillName = found.name,
                                    prefillAddress = found.address,
                                    prefillCategory = found.suggestedCategory,
                                    needsReverseGeocode = false
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("+ Add Stop", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = { selectedSearchPlace = null },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss pin", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Action Bar: Pin Spot / Trip Notes / Live GPS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val found = selectedSearchPlace
                        pendingStopDraft = if (found != null) {
                            PendingTripStopDraft(
                                latitude = found.latitude,
                                longitude = found.longitude,
                                prefillName = found.name,
                                prefillAddress = found.address,
                                prefillCategory = found.suggestedCategory,
                                needsReverseGeocode = false
                            )
                        } else {
                            PendingTripStopDraft(
                                latitude = centerLat,
                                longitude = centerLng,
                                needsReverseGeocode = true
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Stop", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showEditTripDetailsDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Trip Info", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                if (myActiveLiveShare != null) {
                    Button(
                        onClick = onStopLiveLocationOnTrip,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = RoseEnd, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop Live", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = {
                            if (DeviceLocationHelper.hasLocationPermission(context)) {
                                centerOnGps(alsoStartLive = true)
                            } else {
                                locPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldCompleted, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Live GPS", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            // Shared Trip Overview Note Strip (if present)
            if (tripPlan.tripNotes.isNotBlank()) {
                Surface(
                    onClick = { showEditTripDetailsDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Notes,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tripPlan.tripNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Collaborative Trip Stops List
            if (tripPlan.stops.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No trip stops planned yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Search any place, address, or Google Maps link above. Anyone in ${group.name} can add schedules, notes, links & photos to every stop.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(tripPlan.stops, key = { _, s -> s.id }) { idx, stop ->
                        val badgeColor = Color(categoryColorArgb(stop.category))
                        val totalStopNotes = stop.notes.size + if (stop.note.isNotBlank()) 1 else 0
                        val latestNoteText = stop.notes.lastOrNull()?.let { "${it.authorName}: ${it.text}" }
                            ?: stop.note

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    centerLat = stop.latitude
                                    centerLng = stop.longitude
                                    focusZoom = 15.5
                                    editingStopId = stop.id
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stop.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = buildString {
                                                append(stop.category)
                                                if (stop.timeText.isNotBlank()) append(" • 🕒 ${stop.timeText}")
                                                val editor = stop.lastEditedByName.ifBlank { stop.addedByName }
                                                if (editor.isNotBlank()) append(" • $editor")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (stop.address.isNotBlank()) {
                                            Text(
                                                text = "📍 ${stop.address}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Reorder & Navigate controls
                                    Column(horizontalAlignment = Alignment.End) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (tripPlan.stops.size > 1) {
                                                IconButton(
                                                    enabled = idx > 0,
                                                    onClick = {
                                                        val list = tripPlan.stops.toMutableList()
                                                        val moved = list.removeAt(idx)
                                                        list.add(idx - 1, moved)
                                                        onSaveTripPlan(tripPlan.copy(stops = list), false)
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    enabled = idx < tripPlan.stops.lastIndex,
                                                    onClick = {
                                                        val list = tripPlan.stops.toMutableList()
                                                        val moved = list.removeAt(idx)
                                                        list.add(idx + 1, moved)
                                                        onSaveTripPlan(tripPlan.copy(stops = list), false)
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    openCoordinatesInExternalMaps(
                                                        context,
                                                        stop.latitude,
                                                        stop.longitude,
                                                        stop.address.ifBlank { stop.name }
                                                    )
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Navigation,
                                                    contentDescription = "Navigate",
                                                    tint = EmeraldCompleted,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Quick-View Inline Media Thumbnails
                                if (stop.media.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        stop.media.forEach { m ->
                                            val bmp = rememberTripMediaBitmap(m)
                                            Box(
                                                modifier = Modifier
                                                    .size(60.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .clickable { quickViewMedia = m to stop.name }
                                            ) {
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = m.caption,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick-View Clickable Links Strip
                                if (stop.links.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        stop.links.forEach { link ->
                                            Surface(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(MeshProtocol.normalizeExternalUrl(link.url)))
                                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        )
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Link,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = link.title,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick-View Latest Collaborative Note + Edit Prompt
                                if (latestNoteText.isNotBlank()) {
                                    Text(
                                        text = "💬 $latestNoteText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildString {
                                            val parts = buildList {
                                                if (totalStopNotes > 0) add("💬 $totalStopNotes note${if (totalStopNotes == 1) "" else "s"}")
                                                if (stop.media.isNotEmpty()) add("📷 ${stop.media.size}")
                                                if (stop.links.isNotEmpty()) add("🔗 ${stop.links.size}")
                                            }
                                            append(if (parts.isNotEmpty()) parts.joinToString(" • ") else "Tap to add notes, schedule, links or photos")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Edit / View →",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add New Stop Collaborative Dialog
    pendingStopDraft?.let { draft ->
        TripStopDetailDialog(
            stopNumber = tripPlan.stops.size + 1,
            existingStop = null,
            initialLat = draft.latitude,
            initialLng = draft.longitude,
            prefillName = draft.prefillName,
            prefillAddress = draft.prefillAddress,
            prefillCategory = draft.prefillCategory,
            needsReverseGeocode = draft.needsReverseGeocode,
            myDisplayName = myDisplayName,
            onSave = { newStop ->
                onSaveTripPlan(tripPlan.copy(stops = tripPlan.stops + newStop), false)
                centerLat = newStop.latitude
                centerLng = newStop.longitude
                focusZoom = 15.0
                selectedSearchPlace = null
                searchQuery = ""
                pendingStopDraft = null
            },
            onDismiss = { pendingStopDraft = null }
        )
    }

    // View / Edit Existing Stop Collaborative Dialog (opened by tapping marker OR card!)
    editingStopId?.let { targetId ->
        val stopIdx = tripPlan.stops.indexOfFirst { it.id == targetId }
        val existing = tripPlan.stops.getOrNull(stopIdx)
        if (existing != null) {
            TripStopDetailDialog(
                stopNumber = stopIdx + 1,
                existingStop = existing,
                initialLat = existing.latitude,
                initialLng = existing.longitude,
                myDisplayName = myDisplayName,
                onSave = { updated ->
                    val nextStops = tripPlan.stops.map { if (it.id == updated.id) updated else it }
                    onSaveTripPlan(tripPlan.copy(stops = nextStops), false)
                    editingStopId = null
                },
                onDelete = {
                    val nextStops = tripPlan.stops.filterNot { it.id == existing.id }
                    onSaveTripPlan(tripPlan.copy(stops = nextStops), false)
                    editingStopId = null
                },
                onDismiss = { editingStopId = null }
            )
        } else {
            editingStopId = null
        }
    }

    // Full-screen photo preview when tapping an inline thumbnail on a stop card
    quickViewMedia?.let { (mediaItem, spotTitle) ->
        val localPath = mediaItem.localPath.takeIf { it.isNotBlank() && File(it).exists() }
        if (localPath != null) {
            BuiltInImageViewerDialog(
                media = SharedMediaPayload(
                    fileName = "$spotTitle.jpg",
                    mimeType = mediaItem.mimeType,
                    fileSizeBytes = File(localPath).length(),
                    localPath = localPath,
                    caption = "$spotTitle • Added by ${mediaItem.addedByName}"
                ),
                onDismiss = { quickViewMedia = null },
                onOpenExternally = {},
                onSaveToGallery = {}
            )
        } else {
            val bmp = rememberTripMediaBitmap(mediaItem)
            AlertDialog(
                onDismissRequest = { quickViewMedia = null },
                title = { Text(spotTitle) },
                text = {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = mediaItem.caption,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { quickViewMedia = null }) { Text("Close") }
                }
            )
        }
    }

    // Collaborative Trip Details Dialog (Trip Name, Date Range, Shared Overview Notes)
    if (showEditTripDetailsDialog) {
        var titleDraft by remember(tripPlan.tripTitle) { mutableStateOf(tripPlan.tripTitle) }
        var dateDraft by remember(tripPlan.tripDateText) { mutableStateOf(tripPlan.tripDateText) }
        var notesDraft by remember(tripPlan.tripNotes) { mutableStateOf(tripPlan.tripNotes) }
        AlertDialog(
            onDismissRequest = { showEditTripDetailsDialog = false },
            title = { Text("Collaborative Trip Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Any member of ${group.name} can edit trip details & notes. Changes sync E2EE automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("Trip Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dateDraft,
                        onValueChange = { dateDraft = it },
                        label = { Text("Trip Dates (e.g., Dec 19–21)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesDraft,
                        onValueChange = { notesDraft = it },
                        label = { Text("Shared Trip Notes (packing, carpool, budget...)") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveTripPlan(
                            tripPlan.copy(
                                tripTitle = titleDraft.trim().ifBlank { "${group.name} Trip" },
                                tripDateText = dateDraft.trim(),
                                tripNotes = notesDraft.trim()
                            ),
                            false
                        )
                        showEditTripDetailsDialog = false
                    }
                ) { Text("Save & Sync") }
            },
            dismissButton = {
                TextButton(onClick = { showEditTripDetailsDialog = false }) { Text("Cancel") }
            }
        )
    }
}
