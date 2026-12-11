# DayPulse — Habit/Task Tracker & Private E2EE Chat for Android

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

**Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
**Repository:** https://github.com/osman-sameer/DayPulse

A modern Jetpack Compose + Room v11 + Jetpack Glance Android app combining **Simple** & **Complex** task tracking, custom **Labels**, **Multi-Reminders**, **Rich-Text Notes**, **3 Home Screen Widgets**, **Zero-Knowledge E2EE Messaging & Calling** (Wi-Fi LAN, 4G/5G Personal Cloud, and Offline Bluetooth), **Collaborative Trip Planner Maps**, **Biometric + PIN App/Chat Lock**, and **Reciprocal Last Seen & Read Receipts**.

## Features

1. **Task Categories & Labels**
   - **Simple Tasks** (e.g., taking meds, making an appointment, calling a friend): quick **Done / Not Done** toggle with customizable **single or multiple daily reminders** and notification **Mark Done** actions.
   - **Complex Tasks** (e.g., deep work, study sprints): live progress bar, automatic **Productive Time** (while running) and **Idle Time** (while paused), **Focus Efficiency %**, and manual time logging.
   - **Labels & Grouping**: Organize tasks under starter labels (`Health`, `Work`, `Groceries / Errands`, `Personal`, `Fitness`, `Study`) or create custom labels, with label filtering and grouped sections on Today's Tasks.
2. **4-Tab Interface + Animated `+` Speed-Dial FAB**
   - **Calendar (Tab 1 — Landing Page)**: Monthly calendar grid with status dots (`Scheduled`, `Active`, `Completed`), clickable profile display photo (upload from gallery or capture with camera), personalized greeting, and selected-day agenda with quick toggles.
   - **Today's Tasks (Tab 2)**: Daily summary hero card (completion %, total Productive vs. Idle time), label filter chips, Grouped vs. List view toggle, and live 1-second progress & idle tracking.
   - **Connect & Chat (Tab 3 — Local Wi-Fi & Bluetooth P2P)**:
     - **Individual Local Accounts**: Create your display name, `@handle`, and connect code (`DP-XXXX`) with zero cloud server required.
     - **Nearby Discovery & Friend-Connects**: Automatic mDNS/NSD (`_daypulse._tcp.`) Wi-Fi discovery, Bluetooth RFCOMM paired-device discovery, manual local IP fallback, and Accept/Decline friend requests.
     - **In-Chat Sharing & Friend Reminders**: Chat directly with friends, share Tasks/Habits (1-tap **Import Task**), share Rich-Text Notes preserving all formatting (1-tap **Save Note**), and **Create Reminders for Friends** (1-tap **Accept & Schedule**).
     - **Local Push Notifications**: Foreground `NearbyMessagingService` delivers instant local notifications over Wi-Fi and Bluetooth (tapping opens the friend's chat thread) and auto-flushes queued offline messages when peers reconnect.
   - **Settings (Tab 4)**: Manage local user profile & display photo (gallery upload or camera capture), toggle a customizable **Daily Summary Notification** (choose morning time; tapping opens Today's Tasks), switch between **System**, **Day Mode**, and **Night Mode**, and build up to **4 User-Created Color Themes** (Primary, Secondary, Tertiary HSV color picker) with **Save as Default** and full persistence across app restarts.
   - **Expandable `+` Speed-Dial Floating Button (All Tabs)**: A circular `+` button hovering on every tab rotates (`0° → 45°`) and smoothly expands into **New Note** (Pencil → Rich Text Note Editor) and **New Task** (`AddTaskScreen`).
3. **Three Home Screen Widgets (Jetpack Glance)**
   - **DayPulse Today's Tasks**: All tasks of today (Done/Not Done for Simple tasks; progress + Productive/Idle + Start/Pause, Resume, End for Complex tasks).
   - **DayPulse Simple Task**: Pin **one** Simple task to your home screen for one-tap **Completed / Not Completed** toggling.
   - **DayPulse Complex Task**: Pin **one** Complex task to track live progress, Productive Time, Idle Time, and Focus % with Start/Pause, Resume, and End controls.

## Building

```powershell
$env:JAVA_HOME = "C:\Users\osman\.jdks\jdk-21.0.13+9"
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Developer Documentation

- **[Architecture](docs/ARCHITECTURE.md)** — MVVM layers, Room v2 ER schema & migration, recurrence & multi-reminder engine, Productive/Idle time math, and session state machine.
- **[UI/UX Design Strategy](docs/UI_UX_DESIGN.md)** — Design principles, information architecture, Material 3 visual system, screen-by-screen UX breakdown, widget parity, and accessibility.
- **[Development Guide](docs/DEVELOPMENT_GUIDE.md)** — Toolchain setup, directory map, Gradle/ADB workflows, testing, and troubleshooting.
- **[Home Screen Widgets Guide](docs/WIDGET_GUIDE.md)** — All 3 Jetpack Glance widgets, configuration activities, bidirectional Room sync, and battery-aware 60-second refresh scheduling.
