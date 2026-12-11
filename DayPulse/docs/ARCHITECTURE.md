# DayPulse Architecture

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

This document describes the internal architecture, data model, recurrence & reminder engine, and state lifecycle of **DayPulse** (`com.daypulse.app`).

---

## 1. High-Level Overview

DayPulse follows a layered **MVVM + Single Source of Truth** architecture built on **Kotlin**, **Jetpack Compose (Material 3)**, **Room (v2)**, **Jetpack Glance**, and **AlarmManager** notifications:

```mermaid
flowchart TD
    subgraph UI["UI Layer (Jetpack Compose)"]
        A[MainActivity & Bottom Navigation]
        B[CalendarScreen - Tab 1]
        C[TodayTasksScreen - Tab 2]
        D[AddTaskScreen - Tab 3]
        VM[DayPulseViewModel]
    end

    subgraph Widgets["Home Screen Widgets (Jetpack Glance)"]
        W1[DayPulseWidget - All Today Tasks]
        W2[SimpleTaskWidget - Single Simple Toggle]
        W3[ComplexTaskWidget - Single Complex Tracker]
        CFG[Simple & Complex Config Activities]
        CB[TaskWidgetActionCallback]
        UP[DayPulseWidgetUpdater & WidgetRefreshReceiver]
    end

    subgraph Reminders["Notification & Reminder Layer"]
        SCH[TaskReminderScheduler]
        RCV[TaskReminderReceiver]
    end

    subgraph Domain["Domain Layer (Pure Kotlin)"]
        ENG[TaskScheduleEngine]
        OCC[TaskOccurrence]
    end

    subgraph Data["Data Layer (Room / SQLite v2)"]
        REPO[TaskRepository]
        TDAO[TaskDao]
        LDAO[LabelDao]
        DB[(DayPulseDatabase - daypulse.db)]
    end

    A --> B & C & D
    B & C & D --> VM
    VM --> REPO
    CB --> REPO
    CFG --> REPO
    W1 & W2 & W3 --> REPO
    RCV --> REPO
    REPO --> ENG
    REPO --> TDAO & LDAO
    TDAO & LDAO --> DB
    REPO -->|Triggers updateAll + Alarm sync| UP
    REPO -->|Schedules 1..N Alarms| SCH
    SCH --> RCV
    UP --> W1 & W2 & W3
```

### Core Design Principles

- **Single Source of Truth**: The Compose UI (`Flow`), all three Home Screen Widgets (suspend snapshots), and the Reminder notification receiver read and write through `TaskRepository` backed by `DayPulseDatabase`.
- **Two First-Class Task Categories (`TaskType`)**:
  - **`SIMPLE`**: Done / Not Done toggle tasks (taking meds, calling a friend, booking an appointment) with customizable single or multiple daily reminders and no progress bar clutter.
  - **`COMPLEX`**: Progress-tracked activities with live **Productive Time**, **Idle Time**, **Focus Efficiency %**, and manual time logging.
- **Label Organization**: Tasks belong to reusable labels (`Health`, `Work`, `Groceries / Errands`, `Personal`, `Fitness`, `Study`, plus user-created custom labels) stored in `labels` for filtering and grouped display.
- **Process-Death-Safe Timing**: Complex task productive and idle timers are computed from timestamps (`lastResumedAtEpochMs` and `lastPausedAtEpochMs`), never from volatile in-memory counters.

---

## 2. Database Schema (Room v2 + `MIGRATION_1_2`)

Database file: `daypulse.db` (`DayPulseDatabase`, version `4`). Upgrades from v1 → v2 → v3 → v4 run explicit `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4` without losing user data. Notes live in `notes` (`NoteEntity`), and local P2P contacts & messages live in `friends` (`FriendEntity`) and `chat_messages` (`ChatMessageEntity`).

### Local P2P Wi-Fi & Bluetooth Mesh (`com.daypulse.app.messaging`)

- **`WifiLanMeshTransport`**: Uses Android `NsdManager` (`_daypulse._tcp.`) with `MulticastLock` + local TCP `ServerSocket` for zero-cloud LAN discovery and reliable JSON envelope exchange (`MeshProtocol`).
- **`BluetoothMeshTransport`**: Uses Bluetooth Classic RFCOMM (`8b4f0c92-5d3e-4a7b-9e61-2f1c8d7a4e30`) to discover paired DayPulse peers and exchange identical JSON envelopes completely off-Wi-Fi.
- **`LocalMessagingManager` & `NearbyMessagingService`**: Runs a `connectedDevice` foreground service for real-time local push notifications (`CHANNEL_LOCAL_MESSAGES`), handles friend handshakes (`FRIEND_REQUEST` / `FRIEND_ACCEPT` / `FRIEND_DECLINE`), message deduplication & `ACK` delivery receipts, offline outbox auto-flushing, 1-tap Task/Note importing, and Friend Reminder scheduling.

```mermaid
erDiagram
    TASKS ||--o{ TASK_SESSIONS : "has daily progress"
    LABELS ||--o{ TASKS : "categorizes by label name"

    LABELS {
        INTEGER id PK "auto-generated"
        TEXT name UK "unique label name"
        INTEGER colorIndex "0..5"
    }

    TASKS {
        INTEGER id PK "auto-generated"
        TEXT title
        TEXT description
        TEXT taskType "SIMPLE | COMPLEX"
        TEXT label "e.g. Health, Work, Groceries / Errands"
        TEXT reminderTimesCsv "sorted minute-of-day CSV e.g. 480,780,1200"
        INTEGER scheduledDateEpochDay "LocalDate.toEpochDay()"
        INTEGER startTimeMinutes "0..1439"
        INTEGER endTimeMinutes "0..1439"
        TEXT repeatType "NONE|DAILY|WEEKDAYS|WEEKENDS|WEEKLY|MONTHLY"
        INTEGER repeatDaysMask "7-bit Mon..Sun bitmask"
        INTEGER accentColorIndex "0..5"
        INTEGER createdAtEpochMs
    }

    TASK_SESSIONS {
        INTEGER taskId PK, FK "references TASKS(id) ON DELETE CASCADE"
        INTEGER dateEpochDay PK "LocalDate.toEpochDay()"
        TEXT status "NOT_STARTED|IN_PROGRESS|PAUSED|COMPLETED"
        INTEGER accumulatedElapsedMs "productive time ms"
        INTEGER lastResumedAtEpochMs "nullable"
        INTEGER accumulatedIdleMs "idle time ms"
        INTEGER lastPausedAtEpochMs "nullable"
        INTEGER startedAtEpochMs "nullable"
        INTEGER completedAtEpochMs "nullable"
    }
```

---

## 3. Recurrence & Multi-Reminder Engine

Implemented in `com.daypulse.app.domain.TaskScheduleEngine`:

| `RepeatType` | Matching Rule (`date >= task.scheduledDate` required for all) |
| :--- | :--- |
| `NONE` | `date == task.scheduledDate` |
| `DAILY` | Every day on or after `scheduledDate` |
| `WEEKDAYS` | Monday through Friday |
| `WEEKENDS` | Saturday and Sunday |
| `WEEKLY` | Matches bits set in `repeatDaysMask` (`Mon = 1<<0` .. `Sun = 1<<6`). Falls back to `scheduledDate.dayOfWeek` if mask is `0`. |
| `MONTHLY` | Matches `min(scheduledDate.dayOfMonth, date.lengthOfMonth())` (e.g., Jan 31 clamps to Feb 28/29). |

### Customizable Multi-Reminders (`TaskReminderScheduler` & `TaskReminderReceiver`)

- A task stores 0, 1, or many reminder times in `reminderTimesCsv` (e.g. `"480,780,1200"` for 8:00 AM, 1:00 PM, 8:00 PM).
- For each reminder minute, `TaskScheduleEngine.nextReminderEpochMs()` computes the next future trigger matching the task's recurrence rule and schedules an `AlarmManager.setAndAllowWhileIdle(RTC_WAKEUP, ...)` broadcast.
- When triggered, `TaskReminderReceiver` checks whether the task is already `COMPLETED` for today; if still pending, it posts a high-priority notification with a one-tap **Mark Done** action button and reschedules the next recurring trigger.
- `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, and `DATE_CHANGED` automatically reschedule all active reminders.

---

## 4. Session State Machine & Productive / Idle Time Math

### Simple Tasks (`TaskType.SIMPLE`)

Simple tasks toggle directly between `NOT_STARTED` (`0%`) and `COMPLETED` (`100%`) via `transitionToggleSimpleDone()`.

### Complex Tasks (`TaskType.COMPLEX`)

```mermaid
stateDiagram-v2
    [*] --> NOT_STARTED
    NOT_STARTED --> IN_PROGRESS : Start (tracks Productive Time)
    NOT_STARTED --> COMPLETED : End
    IN_PROGRESS --> PAUSED : Pause / Idle (flushes Productive, starts Idle timer)
    IN_PROGRESS --> COMPLETED : End (flushes Productive)
    PAUSED --> IN_PROGRESS : Resume (flushes Idle, resumes Productive timer)
    PAUSED --> COMPLETED : End (flushes Idle)
    COMPLETED --> IN_PROGRESS : Restart (resets Productive & Idle to 0)
```

### Formulas

1. **Productive Time (`productiveMs`)**:
   - `IN_PROGRESS`: `accumulatedElapsedMs + max(0, nowEpochMs - lastResumedAtEpochMs)`
   - `PAUSED` / `COMPLETED`: `accumulatedElapsedMs`
2. **Idle Time (`idleMs`)**:
   - `PAUSED`: `accumulatedIdleMs + max(0, nowEpochMs - lastPausedAtEpochMs)`
   - `IN_PROGRESS` / `COMPLETED`: `accumulatedIdleMs`
3. **Focus Efficiency (`focusEfficiencyPercent`)**:
   - `productiveMs * 100 / (productiveMs + idleMs)` (omitted if total time is `0`)
4. **Progress Fraction (`progressFraction`)**:
   - `SIMPLE`: `1.0` if `COMPLETED`, else `0.0`
   - `COMPLEX`: `1.0` if `COMPLETED`, `0.0` if `NOT_STARTED`, else `clamp(productiveMs / plannedDurationMs, 0.0, 1.0)`
5. **Manual Time Logging (`transitionLogManualTime`)**:
   - Adds user-specified productive and/or idle minutes directly to `accumulatedElapsedMs` and `accumulatedIdleMs` without disrupting ongoing timers.

---

## 5. UI Layer & Live Ticker

- **`MainActivity`**: Hosts a Material 3 `Scaffold` with a 4-tab `NavigationBar` (`Calendar`, `Today`, `Add`, `Settings`), applies the persisted `ThemeMode` (`SYSTEM`, `DAY`, `NIGHT`) via `UserPreferencesRepository`, requests `POST_NOTIFICATIONS` gracefully on Android 13+ when saving reminders, and handles `EXTRA_INITIAL_TAB` deep links from all widgets.
- **`DayPulseViewModel`**: Exposes reactive `StateFlow` streams (`labels`, `selectedLabelFilter`, `groupByLabel`, `monthIndicators`, `selectedDateTasks`, `todayTasks`).
- **Live 1-Second Ticker**: `TodayTasksScreen` and `CalendarScreen` tick `nowEpochMs` every `1000 ms` whenever any Complex task is `IN_PROGRESS` (Productive Time ticking) or `PAUSED` (Idle Time ticking).

For the complete visual design system, progressive disclosure patterns, and widget UX strategy, see [UI/UX Design Strategy](UI_UX_DESIGN.md).
