# DayPulse Development Guide

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

This guide covers local environment setup, project structure, build and test workflows, deployment via ADB, and patterns for extending DayPulse.

---

## 1. Tech Stack & Toolchain

| Component | Version | Purpose |
| :--- | :--- | :--- |
| **JDK** | Temurin JDK 21 (`21.0.13+9`) | Full JDK including `jlink.exe` required by AGP |
| **Android SDK** | Compile / Target API 35, Min API 26 | Native `java.time` (`LocalDate`, `LocalTime`, `YearMonth`) |
| **Gradle Wrapper** | `8.11.1` | Reproducible CLI & IDE builds |
| **Android Gradle Plugin** | `8.7.3` | Android build pipeline |
| **Kotlin** | `2.0.21` | Language + Compose compiler plugin |
| **KSP** | `2.0.21-1.0.28` | Room annotation processing |
| **Jetpack Compose BOM** | `2024.12.01` | Material 3 UI & Icons Extended |
| **Room** | `2.6.1` | Local SQLite persistence (`v2` + `MIGRATION_1_2`) & Kotlin `Flow` |
| **Jetpack Glance** | `1.1.1` | Three declarative Home Screen AppWidgets |

Dependency versions are centrally managed in `gradle/libs.versions.toml`.

---

## 2. Project Directory Layout

```text
DayPulse/
├── app/
│   ├── build.gradle.kts                          # Module build config & dependencies
│   ├── proguard-rules.pro                        # R8 / ProGuard keep rules
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml               # Activity, 3 Widgets, Config Activities, Reminder Receiver
│       │   ├── java/com/daypulse/app/
│       │   │   ├── DayPulseApp.kt                # Application singleton, notification channel & default labels
│       │   │   ├── MainActivity.kt               # Edge-to-edge 3-tab Scaffold, permissions & deep links
│       │   │   ├── data/
│       │   │   │   ├── local/
│       │   │   │   │   ├── Converters.kt         # Room enum converters (RepeatType, TaskStatus, TaskType)
│       │   │   │   │   ├── DayPulseDatabase.kt   # RoomDatabase v2 + MIGRATION_1_2
│       │   │   │   │   ├── LabelDao.kt           # Label catalog DAO
│       │   │   │   │   ├── LabelEntity.kt        # Label entity & starter defaults
│       │   │   │   │   ├── TaskDao.kt            # Flow & snapshot DAO queries
│       │   │   │   │   ├── TaskEntity.kt         # Task/habit definition (type, label, reminders, schedule)
│       │   │   │   │   └── TaskSessionEntity.kt  # Per-day execution (productive & idle time)
│       │   │   │   ├── model/
│       │   │   │   │   ├── RepeatType.kt         # RepeatType enum & RepeatDaysMask bitmask
│       │   │   │   │   ├── TaskStatus.kt         # TaskStatus enum
│       │   │   │   │   └── TaskType.kt           # SIMPLE vs COMPLEX enum
│       │   │   │   └── repository/
│       │   │   │       └── TaskRepository.kt     # Single source of truth + reminder & widget sync
│       │   │   ├── domain/
│       │   │   │   ├── TaskOccurrence.kt         # Task + Session view model & CalendarDayIndicator
│       │   │   │   └── TaskScheduleEngine.kt     # Pure recurrence, productive/idle, reminder & transition engine
│       │   │   ├── reminder/
│       │   │   │   ├── TaskReminderScheduler.kt  # Notification channel & AlarmManager multi-reminder scheduling
│       │   │   │   └── TaskReminderReceiver.kt   # Reminder notifications, Mark Done action & boot reschedule
│       │   │   ├── ui/
│       │   │   │   ├── DayPulseViewModel.kt      # Shared state holder (tabs, labels, filters, grouping)
│       │   │   │   ├── screens/
│       │   │   │   │   ├── CalendarScreen.kt     # Tab 1: Monthly calendar + selected day agenda
│       │   │   │   │   ├── TodayTasksScreen.kt   # Tab 2: Label filters/groups, Simple & Complex cards
│       │   │   │   │   └── AddTaskScreen.kt      # Tab 3: Category, labels, multi-reminders, schedule & repeat
│       │   │   │   └── theme/
│       │   │   │       └── Theme.kt              # Light/dark Material 3 palette & typography
│       │   │   └── widget/
│       │   │       ├── DayPulseWidget.kt         # Widget 1: All tasks of today
│       │   │       ├── DayPulseWidgetReceiver.kt
│       │   │       ├── SimpleTaskWidget.kt       # Widget 2: Single Simple task Done / Not Done toggle
│       │   │       ├── SimpleTaskWidgetReceiver.kt
│       │   │       ├── ComplexTaskWidget.kt      # Widget 3: Single Complex task Productive/Idle tracker
│       │   │       ├── ComplexTaskWidgetReceiver.kt
│       │   │       ├── SimpleTaskWidgetConfigActivity.kt # Config pickers for Simple & Complex widgets
│       │   │       ├── WidgetBindingStore.kt     # SharedPreferences appWidgetId -> taskId store
│       │   │       ├── DayPulseWidgetUpdater.kt  # Updates all 3 widgets & manages 60s AlarmManager loop
│       │   │       └── TaskWidgetActionCallback.kt # Toggle Done / Start / Pause / Resume / End actions
│       │   └── res/
│       │       ├── drawable/                     # Adaptive launcher & widget vector icons
│       │       ├── layout/widget_loading.xml     # Initial placeholder before Glance renders
│       │       ├── mipmap-anydpi-v26/            # Adaptive launcher icon manifests
│       │       ├── values/                       # strings.xml, themes.xml
│       │       └── xml/                          # daypulse_widget_info, simple_task_widget_info, complex_task_widget_info
│       └── test/java/com/daypulse/app/
│           └── TaskScheduleEngineTest.kt         # 11 JVM unit tests for scheduling, reminders & lifecycle
├── docs/                                         # Developer documentation
├── gradle/
│   ├── libs.versions.toml                        # Version catalog
│   └── wrapper/                                  # Gradle 8.11.1 wrapper
├── build.gradle.kts
├── gradle.properties
├── local.properties                              # Local Android SDK path (gitignored)
└── settings.gradle.kts
```

---

## 3. Environment Setup & Build Commands

### Local Configuration

Ensure `local.properties` points to your Android SDK directory:

```properties
sdk.dir=C\:\\Users\\<username>\\AppData\\Local\\Android\\Sdk
```

Set `JAVA_HOME` to a **full JDK 17 or 21** (must include `bin/jlink.exe`; JetBrains Runtime `jbr` does not bundle `jlink.exe`):

```powershell
$env:JAVA_HOME = "C:\Users\osman\.jdks\jdk-21.0.13+9"
```

### Common Gradle Commands

```powershell
# Run JVM unit tests
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug

# Build R8-optimized release APK (minified, resource-shrunk, profileable, locally signed)
.\gradlew.bat assembleRelease

# Run unit tests + build debug APK together
.\gradlew.bat testDebugUnitTest assembleDebug
```

### Build Outputs

- **Debug APK**: `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK (Optimized)**: `app/build/outputs/apk/release/app-release.apk`
- **Unit Test HTML Report**: `app/build/reports/tests/testDebugUnitTest/index.html`

---

## 4. Installing & Debugging on a Device or Emulator

```powershell
# 1. Verify connected device
C:\Users\osman\AppData\Local\Android\Sdk\platform-tools\adb.exe devices

# 2. Install or upgrade APK (preserves existing data via MIGRATION_1_2)
C:\Users\osman\AppData\Local\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk

# 3. Launch DayPulse
C:\Users\osman\AppData\Local\Android\Sdk\platform-tools\adb.exe shell am start -n com.daypulse.app/.MainActivity
```

---

## 5. Testing Coverage

Automated unit tests in `app/src/test/java/com/daypulse/app/TaskScheduleEngineTest.kt` (11 unit tests):

- Recurrence rules (`NONE`, `DAILY`, `WEEKDAYS`, `WEEKENDS`, custom `WEEKLY` bitmask, `MONTHLY` end-of-month clamping)
- Planned duration math (standard, overnight, equal-time fallback)
- Simple Task Done / Not Done toggle and binary progress
- Complex Task Productive Time, Idle Time (while paused), Focus Efficiency %, and End totals
- Manual Productive & Idle time logging
- Multi-reminder CSV encoding/parsing and next future reminder timestamp resolution
- Calendar day indicator priority (`NONE`, `SCHEDULED`, `IN_PROGRESS`, `COMPLETED`)

---

## 6. Troubleshooting

- **`jlink executable ... does not exist`**: Point `JAVA_HOME` to a full JDK 21 (e.g., `C:\Users\osman\.jdks\jdk-21.0.13+9`), not a JRE/JBR.
- **Notifications not showing on Android 13+**: Ensure Notifications are allowed for DayPulse in **Android Settings → Apps → DayPulse → Notifications**.
- **Widget picker changes not reflected**: Re-install the APK or remove and re-add the widget on your launcher if `*_widget_info.xml` metadata changed.
