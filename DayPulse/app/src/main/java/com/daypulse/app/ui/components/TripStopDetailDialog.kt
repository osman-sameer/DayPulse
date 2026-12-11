/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.daypulse.app.data.local.TripMediaStorage
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.data.model.TripStop
import com.daypulse.app.data.model.TripStopLink
import com.daypulse.app.data.model.TripStopMedia
import com.daypulse.app.data.model.TripStopNote
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.messaging.PlaceSearchHelper
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.IndigoPrimary
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val CollaborativeCategories = listOf("Meetup", "Stay", "Food", "Attraction", "Parking")
private val QuickDayPills = listOf("Day 1", "Day 2", "Day 3", "Day 4")
private const val MAX_MEDIA_PER_STOP = 4

@Composable
fun rememberTripMediaBitmap(media: TripStopMedia): Bitmap? {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = media.id, key2 = media.localPath, key3 = media.previewBase64.length) {
        value = withContext(Dispatchers.IO) {
            val fromFile = media.localPath.takeIf { it.isNotBlank() }?.let { path ->
                val f = File(path)
                if (f.exists() && f.length() > 0L) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
            }
            if (fromFile != null) return@withContext fromFile
            if (media.previewBase64.isNotBlank()) {
                runCatching {
                    val bytes = Base64.decode(media.previewBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            } else null
        }
    }
    return bmp
}

/**
 * Collaborative Trip Marker Quick-View & Editor Dialog:
 * Any group member can view & edit a marker's details, schedule time, attached photos/media,
 * clickable web/booking/Maps links, and multi-author group notes — synced E2EE across the group.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripStopDetailDialog(
    stopNumber: Int,
    existingStop: TripStop?,
    initialLat: Double,
    initialLng: Double,
    prefillName: String = "",
    prefillAddress: String = "",
    prefillCategory: String = "Meetup",
    needsReverseGeocode: Boolean = false,
    myDisplayName: String,
    onSave: (TripStop) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timeFormatter = remember { DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault()) }

    var stopName by remember(existingStop?.id, prefillName) { mutableStateOf(existingStop?.name ?: prefillName) }
    var stopAddress by remember(existingStop?.id, prefillAddress) { mutableStateOf(existingStop?.address ?: prefillAddress) }
    var stopCategory by remember(existingStop?.id, prefillCategory) { mutableStateOf(existingStop?.category ?: prefillCategory) }
    var stopTime by remember(existingStop?.id) { mutableStateOf(existingStop?.timeText.orEmpty()) }
    var stopSummaryNote by remember(existingStop?.id) { mutableStateOf(existingStop?.note.orEmpty()) }

    var notes by remember(existingStop?.id) { mutableStateOf(existingStop?.notes.orEmpty()) }
    var links by remember(existingStop?.id) { mutableStateOf(existingStop?.links.orEmpty()) }
    var mediaList by remember(existingStop?.id) { mutableStateOf(existingStop?.media.orEmpty()) }

    var newNoteDraft by remember { mutableStateOf("") }
    var showAddLinkFields by remember { mutableStateOf(false) }
    var newLinkTitle by remember { mutableStateOf("") }
    var newLinkUrl by remember { mutableStateOf("") }
    var showTimePicker by remember { mutableStateOf(false) }
    var isImportingMedia by remember { mutableStateOf(false) }
    var fullScreenMedia by remember { mutableStateOf<TripStopMedia?>(null) }
    var resolvingAddress by remember(existingStop?.id, needsReverseGeocode) { mutableStateOf(existingStop == null && needsReverseGeocode) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isImportingMedia = true
                val imported = withContext(Dispatchers.IO) {
                    TripMediaStorage.importMediaFromUri(
                        context = context,
                        sourceUri = uri,
                        addedByName = myDisplayName,
                        caption = stopName.ifBlank { "Location photo" }
                    )
                }
                isImportingMedia = false
                if (imported != null) {
                    mediaList = (mediaList + imported).take(MAX_MEDIA_PER_STOP)
                }
            }
        }
    }

    LaunchedEffect(existingStop?.id, needsReverseGeocode, initialLat, initialLng) {
        if (existingStop == null && needsReverseGeocode) {
            val resolved = PlaceSearchHelper.reverseGeocode(context, initialLat, initialLng)
            resolvingAddress = false
            if (resolved != null) {
                if (stopName.isBlank()) stopName = resolved.name
                if (stopAddress.isBlank()) stopAddress = resolved.address
                stopCategory = resolved.suggestedCategory
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 16.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (existingStop != null) "Stop #$stopNumber • Quick View & Edit" else "Add Trip Stop #$stopNumber",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val meta = buildString {
                        if (existingStop != null && existingStop.addedByName.isNotBlank()) {
                            append("Added by ${existingStop.addedByName}")
                            if (existingStop.lastEditedByName.isNotBlank() && existingStop.lastEditedByName != existingStop.addedByName) {
                                append(" • Edited by ${existingStop.lastEditedByName}")
                            }
                        } else {
                            append("Collaborative stop • Editable by all group members")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        openCoordinatesInExternalMaps(
                            context,
                            existingStop?.latitude ?: initialLat,
                            existingStop?.longitude ?: initialLng,
                            stopAddress.ifBlank { stopName.ifBlank { "Trip Stop" } }
                        )
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Navigation,
                        contentDescription = "Navigate in Google Maps",
                        tint = EmeraldCompleted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (resolvingAddress) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Looking up street address...",
                            style = MaterialTheme.typography.labelMedium,
                            color = IndigoPrimary
                        )
                    }
                } else {
                    Text(
                        text = if (stopAddress.isNotBlank()) "📍 $stopAddress"
                        else MeshProtocol.formatCoordinates(existingStop?.latitude ?: initialLat, existingStop?.longitude ?: initialLng),
                        style = MaterialTheme.typography.labelMedium,
                        color = IndigoPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 1. Quick-View Media Gallery + Attach Media
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Spot Photos & Media (${mediaList.size}/$MAX_MEDIA_PER_STOP)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (mediaList.size < MAX_MEDIA_PER_STOP) {
                            TextButton(
                                enabled = !isImportingMedia,
                                onClick = {
                                    mediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                if (isImportingMedia) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Attach Media", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (mediaList.isEmpty()) {
                        Surface(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Add photos or screenshots of this spot for quick view",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            mediaList.forEach { item ->
                                val bmp = rememberTripMediaBitmap(item)
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { fullScreenMedia = item }
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = item.caption,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable { mediaList = mediaList.filterNot { it.id == item.id } },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    if (item.addedByName.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = item.addedByName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // 2. Editable Name, Address, Category
                OutlinedTextField(
                    value = stopName,
                    onValueChange = { stopName = it },
                    label = { Text("Stop Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stopAddress,
                    onValueChange = { stopAddress = it },
                    label = { Text("Street Address") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CollaborativeCategories.forEach { cat ->
                        FilterChip(
                            selected = stopCategory == cat,
                            onClick = { stopCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // 3. Time Schedule Builder (Day pills + TimePicker + free edit)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Time Schedule",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showTimePicker = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pick Clock Time", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickDayPills.forEach { day ->
                            val selected = stopTime.startsWith(day, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val timePart = stopTime.substringAfter("•", stopTime).trim()
                                    stopTime = if (timePart.isNotBlank() && !QuickDayPills.any { timePart.equals(it, true) }) {
                                        "$day • $timePart"
                                    } else {
                                        day
                                    }
                                },
                                label = { Text(day, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = stopTime,
                        onValueChange = { stopTime = it },
                        label = { Text("Schedule (e.g., Day 1 • 10:30 AM – 12:00 PM)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // 4. Links & Bookings (Website, Menu, Tickets, Google Maps)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Links & Bookings (${links.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showAddLinkFields = !showAddLinkFields },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showAddLinkFields) "Close" else "Add Link", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (showAddLinkFields) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = newLinkTitle,
                                    onValueChange = { newLinkTitle = it },
                                    label = { Text("Label (e.g., Menu, Tickets, Airbnb)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = newLinkUrl,
                                    onValueChange = { newLinkUrl = it },
                                    label = { Text("URL (https://...)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = newLinkUrl.trim().isNotEmpty(),
                                    onClick = {
                                        val normalized = MeshProtocol.normalizeExternalUrl(newLinkUrl)
                                        if (normalized.isNotBlank()) {
                                            val label = newLinkTitle.trim().ifBlank {
                                                normalized.removePrefix("https://").removePrefix("http://").substringBefore('/')
                                            }
                                            links = links + TripStopLink(
                                                id = UUID.randomUUID().toString().take(10),
                                                title = label,
                                                url = normalized,
                                                addedByName = myDisplayName
                                            )
                                            newLinkTitle = ""
                                            newLinkUrl = ""
                                            showAddLinkFields = false
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("Add Link to Spot")
                                }
                            }
                        }
                    }

                    links.forEach { link ->
                        Surface(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(MeshProtocol.normalizeExternalUrl(link.url)))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = link.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = link.url + if (link.addedByName.isNotBlank()) " • by ${link.addedByName}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open link",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                IconButton(
                                    onClick = { links = links.filterNot { it.id == link.id } },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove link", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // 5. Collaborative Group Notes on This Marker Spot
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Collaborative Spot Notes (${notes.size + if (stopSummaryNote.isNotBlank()) 1 else 0})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )

                    if (stopSummaryNote.isNotBlank()) {
                        OutlinedTextField(
                            value = stopSummaryNote,
                            onValueChange = { stopSummaryNote = it },
                            label = { Text("Pinned Summary Note") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    notes.forEach { n ->
                        val tsLabel = remember(n.createdAtEpochMs) {
                            if (n.createdAtEpochMs > 0L) {
                                Instant.ofEpochMilli(n.createdAtEpochMs)
                                    .atZone(ZoneId.systemDefault())
                                    .format(timeFormatter)
                            } else ""
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append(n.authorName)
                                            if (tsLabel.isNotBlank()) append(" • $tsLabel")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TealActive,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = n.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { notes = notes.filterNot { it.id == n.id } },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Delete note", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newNoteDraft,
                            onValueChange = { newNoteDraft = it },
                            placeholder = { Text("Add a note, tip, parking info...", style = MaterialTheme.typography.bodySmall) },
                            shape = RoundedCornerShape(12.dp),
                            maxLines = 3,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            enabled = newNoteDraft.trim().isNotEmpty(),
                            onClick = {
                                val txt = newNoteDraft.trim()
                                if (txt.isNotEmpty()) {
                                    notes = notes + TripStopNote(
                                        id = UUID.randomUUID().toString().take(10),
                                        authorName = myDisplayName.ifBlank { "Member" },
                                        text = txt,
                                        createdAtEpochMs = System.currentTimeMillis()
                                    )
                                    newNoteDraft = ""
                                }
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (newNoteDraft.isNotBlank()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Add note",
                                tint = if (newNoteDraft.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pendingTxt = newNoteDraft.trim()
                    val finalNotes = if (pendingTxt.isNotEmpty()) {
                        notes + TripStopNote(
                            id = UUID.randomUUID().toString().take(10),
                            authorName = myDisplayName.ifBlank { "Member" },
                            text = pendingTxt,
                            createdAtEpochMs = System.currentTimeMillis()
                        )
                    } else notes
                    val now = System.currentTimeMillis()
                    val saved = TripStop(
                        id = existingStop?.id ?: UUID.randomUUID().toString(),
                        name = stopName.trim().ifBlank { "$stopCategory Stop $stopNumber" },
                        category = stopCategory,
                        latitude = existingStop?.latitude ?: initialLat,
                        longitude = existingStop?.longitude ?: initialLng,
                        address = stopAddress.trim(),
                        note = stopSummaryNote.trim(),
                        timeText = stopTime.trim(),
                        addedByName = existingStop?.addedByName?.ifBlank { myDisplayName } ?: myDisplayName,
                        lastEditedByName = myDisplayName,
                        updatedAtEpochMs = now,
                        notes = finalNotes,
                        links = links,
                        media = mediaList
                    )
                    onSave(saved)
                }
            ) {
                Text(if (existingStop != null) "Save & Sync" else "Add Stop")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (existingStop != null && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = RoseEnd, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Remove", color = RoseEnd)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )

    if (showTimePicker) {
        val tpState = rememberTimePickerState(initialHour = 10, initialMinute = 0)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pick Schedule Time") },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                Button(
                    onClick = {
                        val formatted = TaskScheduleEngine.formatTime(tpState.hour * 60 + tpState.minute)
                        val existingDay = QuickDayPills.firstOrNull { stopTime.startsWith(it, ignoreCase = true) }
                        stopTime = if (existingDay != null) "$existingDay • $formatted" else formatted
                        showTimePicker = false
                    }
                ) { Text("Apply Time") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    fullScreenMedia?.let { item ->
        val localPath = item.localPath.takeIf { it.isNotBlank() && File(it).exists() }
        if (localPath != null) {
            BuiltInImageViewerDialog(
                media = SharedMediaPayload(
                    fileName = "${stopName.ifBlank { "trip_spot" }}.jpg",
                    mimeType = item.mimeType,
                    fileSizeBytes = File(localPath).length(),
                    localPath = localPath,
                    caption = item.caption.ifBlank { "Added by ${item.addedByName}" }
                ),
                onDismiss = { fullScreenMedia = null },
                onOpenExternally = {},
                onSaveToGallery = {}
            )
        } else {
            val bmp = rememberTripMediaBitmap(item)
            AlertDialog(
                onDismissRequest = { fullScreenMedia = null },
                title = { Text(stopName.ifBlank { "Spot Photo" }) },
                text = {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = item.caption,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { fullScreenMedia = null }) { Text("Close") }
                }
            )
        }
    }
}
