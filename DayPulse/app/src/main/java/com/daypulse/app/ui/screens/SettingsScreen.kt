/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.model.AppLockSettings
import com.daypulse.app.data.model.CustomThemePreset
import com.daypulse.app.data.model.ThemeMode
import com.daypulse.app.data.model.UserProfile
import com.daypulse.app.data.model.UserSettings
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.security.AppLockManager
import com.daypulse.app.ui.components.NotificationSoundsCard
import com.daypulse.app.ui.components.ProfileAvatar
import com.daypulse.app.ui.components.SetPinDialog
import com.daypulse.app.ui.components.VerifyLockDialog
import com.daypulse.app.ui.theme.RoseEnd
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ColorPickerPresets = listOf(
    Color(0xFF3B5BDB), // Indigo
    Color(0xFF1971C2), // Ocean Blue
    Color(0xFF0C8599), // Deep Cyan
    Color(0xFF0CA678), // Emerald Teal
    Color(0xFF2B8A3E), // Forest Green
    Color(0xFF74B816), // Lime Leaf
    Color(0xFFF59F00), // Warm Amber
    Color(0xFFF76707), // Tangerine
    Color(0xFFE03131), // Crimson
    Color(0xFFD6336C), // Rose Berry
    Color(0xFF9C36B5), // Orchid Purple
    Color(0xFF6741D9)  // Royal Violet
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    userSettings: UserSettings,
    onEditProfilePhoto: () -> Unit,
    onSaveProfile: (UserProfile) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onUpdateDailySummary: (enabled: Boolean, timeMinutes: Int) -> Unit,
    onSendDailySummaryPreview: () -> Unit,
    onCreateCustomTheme: (
        name: String,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        saveAsDefault: Boolean
    ) -> Unit,
    onSelectTheme: (themeId: String) -> Unit,
    onSetDefaultTheme: (themeId: String) -> Unit,
    onDeleteUserTheme: (themeId: String) -> Unit,
    onToggleAndroidChatSound: (Boolean) -> Unit = {},
    onPickAndroidChatSound: () -> Unit = {},
    onPreviewChatSound: () -> Unit = {},
    onToggleAndroidCallSound: (Boolean) -> Unit = {},
    onPickAndroidCallSound: () -> Unit = {},
    onPreviewCallSound: () -> Unit = {},
    onToggleAndroidActivitySound: (Boolean) -> Unit = {},
    onPickAndroidActivitySound: () -> Unit = {},
    onPreviewActivitySound: () -> Unit = {},
    onSetAppLockPin: (String) -> Unit = {},
    onVerifyAppLockPin: (String) -> Boolean = { false },
    onSetAppLockEnabled: (Boolean) -> Unit = {},
    onSetBiometricUnlockEnabled: (Boolean) -> Unit = {},
    onSetAutoLockTimeoutSeconds: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val savedProfile = userSettings.profile
    val appLock = userSettings.appLock
    val biometricsSupported = remember(context) { AppLockManager.canUseBiometrics(context) }

    var nameInput by remember { mutableStateOf(savedProfile.name) }
    var birthdayDate by remember { mutableStateOf(savedProfile.birthday) }
    var manualAgeInput by remember { mutableStateOf(savedProfile.manualAge?.toString().orEmpty()) }
    var emailInput by remember { mutableStateOf(savedProfile.email) }
    var dailyGoalInput by remember { mutableStateOf(savedProfile.dailyGoal) }
    var showBirthdayPicker by remember { mutableStateOf(false) }
    var showSummaryTimePicker by remember { mutableStateOf(false) }
    var showThemeBuilderDialog by remember { mutableStateOf(false) }
    var pendingDeleteTheme by remember { mutableStateOf<CustomThemePreset?>(null) }
    var showSetPinForAppLock by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var pendingVerifyAction by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(savedProfile) {
        nameInput = savedProfile.name
        birthdayDate = savedProfile.birthday
        manualAgeInput = savedProfile.manualAge?.toString().orEmpty()
        emailInput = savedProfile.email
        dailyGoalInput = savedProfile.dailyGoal
    }

    val draftProfile = remember(nameInput, birthdayDate, manualAgeInput, emailInput, dailyGoalInput) {
        UserProfile(
            name = nameInput,
            birthdayEpochDay = birthdayDate?.toEpochDay(),
            manualAge = manualAgeInput.toIntOrNull(),
            email = emailInput,
            dailyGoal = dailyGoalInput
        )
    }
    val resolvedAge = draftProfile.resolvedAge()
    val birthdayFormatter = remember { DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Screen Header
        Column {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Personalize your profile, display mode & custom themes",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Profile Summary Hero Card (reflects active theme primary -> secondary gradient!)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.secondary
                            )
                        )
                    )
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileAvatar(
                        photoPath = savedProfile.photoPath,
                        initials = draftProfile.initials,
                        size = 64.dp,
                        containerColor = Color.White.copy(alpha = 0.22f),
                        contentColor = Color.White,
                        borderColor = Color.White.copy(alpha = 0.8f),
                        showEditBadge = true,
                        onClick = onEditProfilePhoto
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = draftProfile.name.ifBlank { "Set up your profile" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        val metaLine = buildList {
                            if (resolvedAge != null) add("Age $resolvedAge")
                            birthdayDate?.let { add(it.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))) }
                        }.joinToString(" • ").ifEmpty { "Tap photo to upload or use camera" }
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        if (draftProfile.dailyGoal.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = draftProfile.dailyGoal,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }
        }

        // Appearance / Day & Night Mode Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (userSettings.themeMode) {
                            ThemeMode.DAY -> Icons.Filled.LightMode
                            ThemeMode.NIGHT -> Icons.Filled.DarkMode
                            ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Day & Night Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Toggle Day Mode, Night Mode, or Android system settings",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val modes = listOf(
                    Triple(ThemeMode.SYSTEM, "System", Icons.Filled.BrightnessAuto),
                    Triple(ThemeMode.DAY, "Day", Icons.Filled.LightMode),
                    Triple(ThemeMode.NIGHT, "Night", Icons.Filled.DarkMode)
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, (mode, label, icon) ->
                        SegmentedButton(
                            selected = userSettings.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }

        // Color Themes Card (Primary / Secondary / Tertiary Picker + up to 4 User Created Themes)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "App Color Themes",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${userSettings.userThemes.size} / ${CustomThemePreset.MAX_USER_THEMES} user-created themes",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { showThemeBuilderDialog = true },
                        enabled = userSettings.canCreateMoreThemes,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Create")
                    }
                }

                if (!userSettings.canCreateMoreThemes) {
                    Text(
                        text = "Maximum of 4 user-created themes reached. Delete a saved theme to create a new one.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                userSettings.allThemes.forEach { preset ->
                    val isActive = userSettings.activeTheme.id == preset.id
                    val isDefault = userSettings.defaultTheme.id == preset.id
                    ThemePresetRow(
                        preset = preset,
                        isActive = isActive,
                        isDefault = isDefault,
                        onSelect = { onSelectTheme(preset.id) },
                        onSetDefault = { onSetDefaultTheme(preset.id) },
                        onDelete = if (preset.isUserCreated) {
                            { pendingDeleteTheme = preset }
                        } else null
                    )
                }
            }
        }

        // Notification & Call Sounds Card (Separate Chat, Call & Activity tones + Android sound picker)
        NotificationSoundsCard(
            sounds = userSettings.notificationSounds,
            showActivitiesSection = true,
            onToggleAndroidChatSound = onToggleAndroidChatSound,
            onPickAndroidChatSound = onPickAndroidChatSound,
            onPreviewChatSound = onPreviewChatSound,
            onToggleAndroidCallSound = onToggleAndroidCallSound,
            onPickAndroidCallSound = onPickAndroidCallSound,
            onPreviewCallSound = onPreviewCallSound,
            onToggleAndroidActivitySound = onToggleAndroidActivitySound,
            onPickAndroidActivitySound = onPickAndroidActivitySound,
            onPreviewActivitySound = onPreviewActivitySound
        )

        // Daily Summary Notification Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Daily Summary Notification",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Brief morning overview of all tasks for today",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = userSettings.dailySummaryEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateDailySummary(enabled, userSettings.dailySummaryTimeMinutes)
                        }
                    )
                }

                // Choose Daily Summary Time
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showSummaryTimePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Summary Delivery Time",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = TaskScheduleEngine.formatTime(userSettings.dailySummaryTimeMinutes),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = "Tapping the daily summary notification opens DayPulse directly on your Today's Tasks tab.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (userSettings.dailySummaryEnabled) {
                    OutlinedButton(
                        onClick = onSendDailySummaryPreview,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send Preview Summary Now")
                    }
                }
            }
        }

        // Profile Information Form Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Profile Information",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FilledTonalButton(
                        onClick = onEditProfilePhoto,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (savedProfile.photoPath.isNullOrBlank()) "Add Photo" else "Change Photo")
                    }
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Full Name") },
                    placeholder = { Text("e.g., Alex Morgan") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showBirthdayPicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cake,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Birthday",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = birthdayDate?.format(birthdayFormatter) ?: "Tap to select birthday",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (birthdayDate != null) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (birthdayDate != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (birthdayDate != null) {
                            IconButton(
                                onClick = { birthdayDate = null },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear birthday",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "Pick",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = if (birthdayDate != null) {
                        resolvedAge?.toString().orEmpty()
                    } else {
                        manualAgeInput
                    },
                    onValueChange = { value ->
                        if (birthdayDate == null) {
                            manualAgeInput = value.filter { it.isDigit() }.take(3)
                        }
                    },
                    enabled = birthdayDate == null,
                    label = {
                        Text(
                            if (birthdayDate != null) "Age (Auto-calculated from Birthday)"
                            else "Age"
                        )
                    },
                    placeholder = { Text("Enter age or select birthday above") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dailyGoalInput,
                    onValueChange = { dailyGoalInput = it },
                    label = { Text("Daily Focus Goal / Bio (optional)") },
                    placeholder = { Text("e.g., Build consistent morning & focus habits") },
                    leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Email (optional, stored locally)") },
                    placeholder = { Text("e.g., alex@example.com") },
                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onSaveProfile(
                            UserProfile(
                                name = nameInput.trim(),
                                birthdayEpochDay = birthdayDate?.toEpochDay(),
                                manualAge = if (birthdayDate == null) manualAgeInput.toIntOrNull() else null,
                                email = emailInput.trim(),
                                dailyGoal = dailyGoalInput.trim()
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Text(
                        text = "Save Profile",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // App Lock & Biometric Security (OFF by default)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Lock",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (appLock.isAppLockActive) {
                                "Protected with ${if (appLock.biometricEnabled && biometricsSupported) "Biometrics & PIN" else "Backup PIN"} • Hides chat previews"
                            } else {
                                "Off by default • Lock DayPulse with Biometrics & backup PIN"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = appLock.isAppLockActive,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled) {
                                if (appLock.hasPin) {
                                    onSetAppLockEnabled(true)
                                } else {
                                    showSetPinForAppLock = true
                                }
                            } else {
                                pendingVerifyAction = "DISABLE_APP_LOCK"
                            }
                        }
                    )
                }

                if (appLock.hasPin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = if (biometricsSupported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Use Biometrics (Fingerprint / Face)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (biometricsSupported) "PIN stays ready as automatic backup"
                                else "Enroll Fingerprint or Face in Android Settings to enable",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = appLock.biometricEnabled && biometricsSupported,
                            enabled = biometricsSupported,
                            onCheckedChange = onSetBiometricUnlockEnabled
                        )
                    }

                    if (appLock.isAppLockActive) {
                        Text(
                            text = "Auto-Lock When Leaving App",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppLockSettings.TIMEOUT_OPTIONS.forEach { sec ->
                                val selected = appLock.autoLockTimeoutSeconds == sec
                                val label = when (sec) {
                                    0 -> "Immediate"
                                    60 -> "1 min"
                                    else -> "5 min"
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSetAutoLockTimeoutSeconds(sec) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { pendingVerifyAction = "CHANGE_PIN" },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Change Backup PIN")
                    }
                }
            }
        }

        // Privacy / Offline Info Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "100% Private & Offline",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Your profile, custom themes, and tasks are stored locally on your device. DayPulse v1.0.0",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(84.dp))
    }

    if (showSetPinForAppLock) {
        SetPinDialog(
            title = "Set App Lock PIN",
            subtitle = "Choose a 4–6 digit backup PIN. Biometrics will also unlock DayPulse whenever available on your device.",
            onConfirmPin = { newPin ->
                showSetPinForAppLock = false
                onSetAppLockPin(newPin)
                onSetAppLockEnabled(true)
            },
            onDismiss = { showSetPinForAppLock = false }
        )
    }

    if (showChangePinDialog) {
        SetPinDialog(
            title = "Change Backup PIN",
            subtitle = "Your new 4–6 digit PIN applies to both Main App Lock and Individual Locked Chats.",
            onConfirmPin = { newPin ->
                showChangePinDialog = false
                onSetAppLockPin(newPin)
            },
            onDismiss = { showChangePinDialog = false }
        )
    }

    pendingVerifyAction?.let { action ->
        VerifyLockDialog(
            title = if (action == "DISABLE_APP_LOCK") "Turn Off App Lock?" else "Verify Current PIN",
            subtitle = "Confirm with your current PIN or Biometrics to continue.",
            biometricEnabled = appLock.biometricEnabled,
            onVerifyPin = onVerifyAppLockPin,
            onVerified = {
                pendingVerifyAction = null
                if (action == "DISABLE_APP_LOCK") {
                    onSetAppLockEnabled(false)
                } else {
                    showChangePinDialog = true
                }
            },
            onDismiss = { pendingVerifyAction = null }
        )
    }

    if (showBirthdayPicker) {
        val initialDate = birthdayDate ?: LocalDate.of(1995, 1, 1)
        val initialMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showBirthdayPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            if (!picked.isAfter(LocalDate.now())) {
                                birthdayDate = picked
                            }
                        }
                        showBirthdayPicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBirthdayPicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showSummaryTimePicker) {
        val summaryTimeState = rememberTimePickerState(
            initialHour = (userSettings.dailySummaryTimeMinutes / 60).coerceIn(0, 23),
            initialMinute = (userSettings.dailySummaryTimeMinutes % 60).coerceIn(0, 59),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showSummaryTimePicker = false },
            title = { Text("Daily Summary Time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = summaryTimeState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedMinutes = summaryTimeState.hour * 60 + summaryTimeState.minute
                        onUpdateDailySummary(true, pickedMinutes)
                        showSummaryTimePicker = false
                    }
                ) {
                    Text("Save Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSummaryTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showThemeBuilderDialog) {
        CustomThemeBuilderDialog(
            initialPrimary = Color(userSettings.activeTheme.primaryArgb),
            initialSecondary = Color(userSettings.activeTheme.secondaryArgb),
            initialTertiary = Color(userSettings.activeTheme.tertiaryArgb),
            suggestedName = "My Theme ${userSettings.userThemes.size + 1}",
            onDismiss = { showThemeBuilderDialog = false },
            onSaveAndApply = { name, primaryArgb, secondaryArgb, tertiaryArgb, saveAsDefault ->
                showThemeBuilderDialog = false
                onCreateCustomTheme(name, primaryArgb, secondaryArgb, tertiaryArgb, saveAsDefault)
            }
        )
    }

    pendingDeleteTheme?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTheme = null },
            title = { Text("Delete custom theme?") },
            text = { Text("Remove \"${target.name}\"? If it is currently active or default, DayPulse will switch back safely.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteUserTheme(target.id)
                        pendingDeleteTheme = null
                    }
                ) {
                    Text("Delete", color = RoseEnd)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTheme = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ThemePresetRow(
    preset: CustomThemePreset,
    isActive: Boolean,
    isDefault: Boolean,
    onSelect: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 3 Swatch Dots (Primary, Secondary, Tertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SwatchDot(color = Color(preset.primaryArgb))
                SwatchDot(color = Color(preset.secondaryArgb))
                SwatchDot(color = Color(preset.tertiaryArgb))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (preset.isUserCreated) {
                        SmallTag(
                            text = "User Created",
                            bgColor = MaterialTheme.colorScheme.secondaryContainer,
                            textColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        SmallTag(
                            text = "Built-in",
                            bgColor = MaterialTheme.colorScheme.surfaceVariant,
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isDefault) {
                        SmallTag(
                            text = "Default",
                            bgColor = MaterialTheme.colorScheme.tertiaryContainer,
                            textColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    if (isActive) {
                        SmallTag(
                            text = "Active",
                            bgColor = MaterialTheme.colorScheme.primary,
                            textColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            // Set as Default toggle button
            IconButton(
                onClick = onSetDefault,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (isDefault) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (isDefault) "Default theme" else "Set as default theme",
                    tint = if (isDefault) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete custom theme",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SwatchDot(color: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
    )
}

@Composable
private fun SmallTag(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private enum class ThemeColorSlot(val title: String, val subtitle: String) {
    PRIMARY("Primary Color", "Buttons, active tab & headers"),
    SECONDARY("Secondary Color", "Active progress & accents"),
    TERTIARY("Tertiary Color", "Highlights, paused & badges")
}

@Composable
private fun CustomThemeBuilderDialog(
    initialPrimary: Color,
    initialSecondary: Color,
    initialTertiary: Color,
    suggestedName: String,
    onDismiss: () -> Unit,
    onSaveAndApply: (
        name: String,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        saveAsDefault: Boolean
    ) -> Unit
) {
    var themeName by remember { mutableStateOf(suggestedName) }
    var primaryColor by remember { mutableStateOf(initialPrimary) }
    var secondaryColor by remember { mutableStateOf(initialSecondary) }
    var tertiaryColor by remember { mutableStateOf(initialTertiary) }
    var saveAsDefault by remember { mutableStateOf(true) }
    var editingSlot by remember { mutableStateOf<ThemeColorSlot?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.ColorLens,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Create Custom Theme")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live 3-Color Preview Strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(primaryColor, secondaryColor)))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = themeName.ifBlank { suggestedName },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Live preview • User Created",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Surface(
                            color = tertiaryColor,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Accent",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (tertiaryColor.luminance() > 0.45f) Color(0xFF0F172A) else Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = themeName,
                    onValueChange = { themeName = it },
                    label = { Text("Theme Name") },
                    placeholder = { Text("e.g., Ocean Breeze, Sunset") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                ColorSlotPickerRow(
                    slot = ThemeColorSlot.PRIMARY,
                    color = primaryColor,
                    onClick = { editingSlot = ThemeColorSlot.PRIMARY }
                )
                ColorSlotPickerRow(
                    slot = ThemeColorSlot.SECONDARY,
                    color = secondaryColor,
                    onClick = { editingSlot = ThemeColorSlot.SECONDARY }
                )
                ColorSlotPickerRow(
                    slot = ThemeColorSlot.TERTIARY,
                    color = tertiaryColor,
                    onClick = { editingSlot = ThemeColorSlot.TERTIARY }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save as Default Theme",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Marked as User Created & stored in preferences",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = saveAsDefault,
                        onCheckedChange = { saveAsDefault = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveAndApply(
                        themeName.trim().ifEmpty { suggestedName },
                        primaryColor.toArgb(),
                        secondaryColor.toArgb(),
                        tertiaryColor.toArgb(),
                        saveAsDefault
                    )
                }
            ) {
                Text("Apply & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    editingSlot?.let { slot ->
        val startColor = when (slot) {
            ThemeColorSlot.PRIMARY -> primaryColor
            ThemeColorSlot.SECONDARY -> secondaryColor
            ThemeColorSlot.TERTIARY -> tertiaryColor
        }
        InteractiveColorPickerDialog(
            title = "Pick ${slot.title}",
            initialColor = startColor,
            onDismiss = { editingSlot = null },
            onColorPicked = { picked ->
                when (slot) {
                    ThemeColorSlot.PRIMARY -> primaryColor = picked
                    ThemeColorSlot.SECONDARY -> secondaryColor = picked
                    ThemeColorSlot.TERTIARY -> tertiaryColor = picked
                }
                editingSlot = null
            }
        )
    }
}

@Composable
private fun ColorSlotPickerRow(
    slot: ThemeColorSlot,
    color: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slot.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${slot.subtitle} • ${formatHex(color)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Pick",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InteractiveColorPickerDialog(
    title: String,
    initialColor: Color,
    onDismiss: () -> Unit,
    onColorPicked: (Color) -> Unit
) {
    val initialHsv = remember(initialColor) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(initialColor.toArgb(), hsv)
        hsv
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0.1f, 1f)) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0.25f, 1f)) }
    var presetBump by remember { mutableIntStateOf(0) }

    val selectedColor = remember(hue, saturation, brightness, presetBump) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    }
    val previewTextColor = if (selectedColor.luminance() > 0.45f) Color(0xFF0F172A) else Color.White

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Color Preview Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(selectedColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatHex(selectedColor),
                        style = MaterialTheme.typography.titleMedium,
                        color = previewTextColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Quick Preset Swatches
                Text(
                    text = "Quick Swatches",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ColorPickerPresets.forEach { preset ->
                        val isMatch = preset.toArgb() == selectedColor.toArgb()
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(preset)
                                .then(
                                    if (isMatch) {
                                        Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(preset.toArgb(), hsv)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    brightness = hsv[2]
                                    presetBump++
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isMatch) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Hue Rainbow Bar + Slider
                Text(
                    text = "Hue (${hue.toInt()}°)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Red,
                                    Color.Yellow,
                                    Color.Green,
                                    Color.Cyan,
                                    Color.Blue,
                                    Color.Magenta,
                                    Color.Red
                                )
                            )
                        )
                )
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(thumbColor = selectedColor)
                )

                // Saturation Slider
                Text(
                    text = "Saturation (${(saturation * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = saturation,
                    onValueChange = { saturation = it },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = selectedColor,
                        activeTrackColor = selectedColor
                    )
                )

                // Brightness Slider
                Text(
                    text = "Brightness (${(brightness * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = brightness,
                    onValueChange = { brightness = it },
                    valueRange = 0.25f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = selectedColor,
                        activeTrackColor = selectedColor
                    )
                )
            }
        },
        confirmButton = {
            Button(onClick = { onColorPicked(selectedColor) }) {
                Text("Use Color")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatHex(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format(Locale.US, "#%06X", rgb)
}
