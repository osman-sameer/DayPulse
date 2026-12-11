/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.model.NotificationSoundSettings

/**
 * Reusable Notification & Call Sounds card displayed in both App Settings and Chat Settings.
 * Lets users keep DayPulse's distinct Chat vs. Activity tones OR toggle & pick any Android
 * system notification sound / ringtone for Chats, Calls, and Activities (Reminders/Tasks/Notes).
 */
@Composable
fun NotificationSoundsCard(
    sounds: NotificationSoundSettings,
    showActivitiesSection: Boolean = true,
    onToggleAndroidChatSound: (Boolean) -> Unit,
    onPickAndroidChatSound: () -> Unit,
    onPreviewChatSound: () -> Unit,
    onToggleAndroidCallSound: (Boolean) -> Unit,
    onPickAndroidCallSound: () -> Unit,
    onPreviewCallSound: () -> Unit,
    onToggleAndroidActivitySound: (Boolean) -> Unit = {},
    onPickAndroidActivitySound: () -> Unit = {},
    onPreviewActivitySound: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (showActivitiesSection) "Notification & Call Sounds" else "Chat & Call Sounds",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Separate tones for Chats, Calls, and Activities — or pick any Android sound",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Chat Messages Sound
            SoundCategoryRow(
                icon = Icons.Filled.Forum,
                title = "Chat Messages & Media",
                subtitle = sounds.chatDisplayLabel,
                toggleLabel = "Use Android notification sound",
                useAndroidSound = sounds.useAndroidChatSound,
                pickButtonLabel = "Pick Android Chat Sound",
                onToggleAndroidSound = onToggleAndroidChatSound,
                onPickAndroidSound = onPickAndroidChatSound,
                onPreview = onPreviewChatSound
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // 2. Incoming Calls Ringtone
            SoundCategoryRow(
                icon = Icons.Filled.Call,
                title = "Voice & Video Calls",
                subtitle = sounds.callDisplayLabel,
                toggleLabel = "Use Android call ringtone",
                useAndroidSound = sounds.useAndroidCallSound,
                pickButtonLabel = "Pick Android Ringtone",
                onToggleAndroidSound = onToggleAndroidCallSound,
                onPickAndroidSound = onPickAndroidCallSound,
                onPreview = onPreviewCallSound
            )

            if (showActivitiesSection) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // 3. Activities Sound (Reminders, Tasks, Notes, Daily Summary)
                SoundCategoryRow(
                    icon = Icons.Filled.NotificationsActive,
                    title = "Reminders, Tasks & Notes",
                    subtitle = sounds.activityDisplayLabel,
                    toggleLabel = "Use Android notification sound",
                    useAndroidSound = sounds.useAndroidActivitySound,
                    pickButtonLabel = "Pick Android Activity Sound",
                    onToggleAndroidSound = onToggleAndroidActivitySound,
                    onPickAndroidSound = onPickAndroidActivitySound,
                    onPreview = onPreviewActivitySound
                )
            }
        }
    }
}

@Composable
private fun SoundCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    toggleLabel: String,
    useAndroidSound: Boolean,
    pickButtonLabel: String,
    onToggleAndroidSound: (Boolean) -> Unit,
    onPickAndroidSound: () -> Unit,
    onPreview: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPreview) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Preview $title sound",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = toggleLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = useAndroidSound,
                onCheckedChange = onToggleAndroidSound
            )
        }

        if (useAndroidSound) {
            FilledTonalButton(
                onClick = onPickAndroidSound,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(pickButtonLabel, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
