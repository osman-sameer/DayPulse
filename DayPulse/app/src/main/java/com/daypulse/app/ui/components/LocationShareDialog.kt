/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.SharedLocationPayload
import com.daypulse.app.messaging.DeviceLocationHelper
import com.daypulse.app.messaging.PlaceSearchHelper
import com.daypulse.app.messaging.PlaceSearchResult
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.RoseEnd
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Interactive Location Picker Dialog supporting BOTH:
 * 1. Drop Location Marker (tap anywhere on the map or snap to GPS + custom place label)
 * 2. Active Live Location (real-time GPS updates for 15 min, 30 min, or 1 hr)
 */
@Composable
fun LocationShareDialog(
    recipientLabel: String,
    onShareMarker: (SharedLocationPayload) -> Unit,
    onStartLiveLocation: (label: String, durationMinutes: Int, lat: Double, lng: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    var modeIndex by remember { mutableIntStateOf(0) } // 0 = Location Marker, 1 = Live Location
    var pinLat by remember { mutableDoubleStateOf(37.7749) }
    var pinLng by remember { mutableDoubleStateOf(-122.4194) }
    var focusZoom by remember { mutableStateOf<Double?>(null) }
    var labelInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var liveDurationMin by remember { mutableIntStateOf(30) }
    var gpsStatus by remember { mutableStateOf("Search an address, paste a Google Maps link, or tap map") }
    var hasResolvedGps by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }

    fun resolvePinnedAddress(lat: Double, lng: Double, overwriteLabel: Boolean) {
        scope.launch {
            gpsStatus = "Looking up address..."
            val resolved = PlaceSearchHelper.reverseGeocode(context, lat, lng)
            if (resolved != null) {
                if (overwriteLabel || labelInput.isBlank()) labelInput = resolved.name
                noteInput = resolved.address
                gpsStatus = "📍 ${resolved.address}"
            } else {
                gpsStatus = "Pinned • ${MeshProtocol.formatCoordinates(lat, lng)}"
            }
        }
    }

    fun fetchMyGps() {
        scope.launch {
            gpsStatus = "Locating via GPS..."
            val coords = DeviceLocationHelper.getFreshOrLastLocation(context)
            if (coords != null) {
                pinLat = coords.first
                pinLng = coords.second
                focusZoom = 15.5
                hasResolvedGps = true
                resolvePinnedAddress(coords.first, coords.second, overwriteLabel = false)
            } else {
                gpsStatus = "GPS unavailable — search an address or tap map"
            }
        }
    }

    LaunchedEffect(searchQuery, modeIndex) {
        val clean = searchQuery.trim()
        if (modeIndex != 0 || clean.length < 3) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        delay(450L)
        isSearching = true
        searchResults = PlaceSearchHelper.searchPlaces(context, clean, pinLat, pinLng)
        isSearching = false
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it } || DeviceLocationHelper.hasLocationPermission(context)
        if (granted) {
            fetchMyGps()
        } else {
            gpsStatus = "Location permission denied — tap map to drop pin"
        }
    }

    LaunchedEffect(Unit) {
        if (DeviceLocationHelper.hasLocationPermission(context)) {
            fetchMyGps()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (modeIndex == 0) Icons.Filled.LocationOn else Icons.Filled.RadioButtonChecked,
                    contentDescription = null,
                    tint = if (modeIndex == 0) MaterialTheme.colorScheme.primary else RoseEnd
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Share Location • $recipientLabel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = modeIndex == 0,
                        onClick = { modeIndex = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text("Drop Pin Marker")
                    }
                    SegmentedButton(
                        selected = modeIndex == 1,
                        onClick = {
                            modeIndex = 1
                            if (!DeviceLocationHelper.hasLocationPermission(context)) {
                                locPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else if (!hasResolvedGps) {
                                fetchMyGps()
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) {
                        Text("Live Location")
                    }
                }

                if (modeIndex == 0) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search address, place, or Maps link...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        searchResults = emptyList()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                scope.launch {
                                    isSearching = true
                                    searchResults = PlaceSearchHelper.searchPlaces(context, searchQuery, pinLat, pinLng)
                                    isSearching = false
                                }
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (searchResults.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            LazyColumn(modifier = Modifier.heightIn(max = 140.dp)) {
                                items(searchResults) { res ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                pinLat = res.latitude
                                                pinLng = res.longitude
                                                focusZoom = 15.8
                                                labelInput = res.name
                                                noteInput = res.address
                                                gpsStatus = "📍 ${res.address}"
                                                searchResults = emptyList()
                                                keyboard?.hide()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = res.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = res.address,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                InteractiveOsmMapView(
                    centerLat = pinLat,
                    centerLng = pinLng,
                    initialZoom = 15.0,
                    focusZoom = focusZoom,
                    markers = listOf(
                        MapPinMarker(
                            id = "selected",
                            latitude = pinLat,
                            longitude = pinLng,
                            label = labelInput.ifBlank { if (modeIndex == 1) "My Live GPS" else "Pinned Spot" },
                            badgeText = if (modeIndex == 1) "●" else "📍",
                            colorArgb = if (modeIndex == 1) 0xFFEF4444.toInt() else 0xFF3B5BDB.toInt(),
                            isLive = modeIndex == 1
                        )
                    ),
                    onRequestMyLocation = {
                        if (DeviceLocationHelper.hasLocationPermission(context)) {
                            fetchMyGps()
                        } else {
                            locPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onTapCoordinate = if (modeIndex == 0) {
                        { lat, lng ->
                            pinLat = lat
                            pinLng = lng
                            resolvePinnedAddress(lat, lng, overwriteLabel = true)
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(185.dp)
                )

                Text(
                    text = gpsStatus,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text(if (modeIndex == 0) "Place Label (e.g., Trailhead, Cafe)" else "Live Note (e.g., On my way!)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (modeIndex == 0) {
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Optional details (parking, gate code...)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Duration:", style = MaterialTheme.typography.labelLarge)
                        listOf(15, 30, 60).forEach { mins ->
                            FilterChip(
                                selected = liveDurationMin == mins,
                                onClick = { liveDurationMin = mins },
                                label = { Text(if (mins == 60) "1 hr" else "${mins}m") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (modeIndex == 0) {
                        onShareMarker(
                            SharedLocationPayload(
                                latitude = pinLat,
                                longitude = pinLng,
                                label = labelInput.trim().ifBlank { "Dropped Pin" },
                                note = noteInput.trim(),
                                isLive = false
                            )
                        )
                    } else {
                        if (!DeviceLocationHelper.hasLocationPermission(context)) {
                            locPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            onStartLiveLocation(
                                labelInput.trim().ifBlank { "Live Location" },
                                liveDurationMin,
                                pinLat,
                                pinLng
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (modeIndex == 1) RoseEnd else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = if (modeIndex == 1) Icons.Filled.MyLocation else Icons.Filled.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (modeIndex == 1) "Start Live (${liveDurationMin}m)" else "Share Marker")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Full-screen interactive Map Viewer dialog when tapping any shared Location Marker or Live Location card.
 */
@Composable
fun LocationMapViewerDialog(
    location: SharedLocationPayload,
    senderTitle: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isLiveNow = location.isCurrentlyLive()
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        title = {
            Column {
                Text(
                    text = location.label.ifBlank { if (isLiveNow) "Live Location" else "Pinned Location" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$senderTitle • ${MeshProtocol.formatCoordinates(location.latitude, location.longitude)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isLiveNow) RoseEnd else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InteractiveOsmMapView(
                    centerLat = location.latitude,
                    centerLng = location.longitude,
                    initialZoom = 16.0,
                    markers = listOf(
                        MapPinMarker(
                            id = "loc",
                            latitude = location.latitude,
                            longitude = location.longitude,
                            label = location.label.ifBlank { senderTitle },
                            badgeText = if (isLiveNow) "●" else "📍",
                            colorArgb = if (isLiveNow) 0xFFEF4444.toInt() else 0xFF3B5BDB.toInt(),
                            isLive = isLiveNow
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                )
                if (location.note.isNotBlank()) {
                    Text(text = location.note, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    openCoordinatesInExternalMaps(context, location.latitude, location.longitude, location.label.ifBlank { senderTitle })
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldCompleted, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Navigate in Maps")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
