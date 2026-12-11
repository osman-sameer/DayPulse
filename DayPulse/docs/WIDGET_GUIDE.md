# Home Screen Widgets Architecture & Guide

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

DayPulse provides **three** resizable Android Home Screen Widgets built with **Jetpack Glance (`androidx.glance:glance-appwidget:1.1.1`)**, tailored to different home screen workflows.

---

## 1. Available Home Screen Widgets

| Widget Name | Default Size | Configurable? | Purpose & Controls |
| :--- | :---: | :---: | :--- |
| **DayPulse Today's Tasks** (`DayPulseWidget`) | `4 × 3` | No | Scrollable list of **all tasks scheduled for today**. Simple tasks show a **Mark / Done** toggle; Complex tasks show a progress bar, Productive/Idle stats, and **Start/Pause**, **Resume**, **End** side toggles. |
| **DayPulse Simple Task** (`SimpleTaskWidget`) | `2 × 2` | Yes (`SimpleTaskWidgetConfigActivity`) | Dedicated compact tile pinned to **one Simple task** (e.g., taking meds, calling a friend). Shows Label, Reminder count, Title, and a large **Completed / Not Completed** toggle button. |
| **DayPulse Complex Task** (`ComplexTaskWidget`) | `4 × 2` | Yes (`ComplexTaskWidgetConfigActivity`) | Dedicated tracker card pinned to **one Complex task**. Shows Label, Status & `%`, `LinearProgressIndicator`, live **Productive Time**, **Idle Time**, **Focus %**, Refresh icon, and **Start/Pause**, **Resume**, **End** toggles. |

Both individual widgets declare `android:widgetFeatures="reconfigurable"` so users can long-press an existing widget on Android 9+ to rebind it to a different task at any time.

---

## 2. Per-Widget Binding & Configuration Flow

1. User drags **DayPulse Simple Task** or **DayPulse Complex Task** onto their home screen.
2. Android launches `SimpleTaskWidgetConfigActivity` or `ComplexTaskWidgetConfigActivity` with `AppWidgetManager.EXTRA_APPWIDGET_ID`.
3. The live picker displays matching tasks grouped by **Label** (`Health`, `Work`, `Groceries / Errands`, etc.), includes a filter toggle to view **All Tasks** (so existing tasks can always be chosen), highlights the currently bound task when reconfiguring, and provides an inline **+ New** dialog to quick-create and immediately pin a task without leaving widget setup.
4. Selecting a task commits `appWidgetId → taskId` synchronously in `WidgetBindingStore` (`SharedPreferences`), sets `RESULT_OK`, triggers targeted Glance `update()` + `updateAll()`, and schedules a short post-finish refresh (350 ms) on `DayPulseApp.appScope` so every launcher renders the bound task reliably.
5. Once placed on the home screen, users can tap the **Switch Task** icon (`ic_widget_swap`) in the widget's top-right corner (or tap an unbound widget directly) to pick or change the pinned task at any time. Each widget uses a unique `data` URI (`daypulse://simple_widget_config/<appWidgetId>`) so multiple pinned widgets never collide.
6. When a widget is removed from the home screen, `onDeleted()` in `SimpleTaskWidgetReceiver` / `ComplexTaskWidgetReceiver` clears its stored binding automatically.

---

## 3. Bidirectional Synchronization Flow

All three widgets, the main Compose app, and notification `"Mark Done"` actions share the same `TaskRepository` and Room database:

```mermaid
sequenceDiagram
    participant User
    participant Widgets as Glance Widgets (All / Simple / Complex)
    participant Callback as TaskWidgetActionCallback
    participant Repo as TaskRepository
    participant Room as DayPulseDatabase
    participant Alarm as AlarmManager / WidgetRefreshReceiver
    participant App as MainActivity (Compose UI)

    User->>Widgets: Tap Toggle Done / Start / Pause / Resume / End
    Widgets->>Callback: onAction(taskId, actionType)
    Callback->>Repo: toggleSimpleTaskDone / startTask / pauseTask / resumeTask / endTask
    Repo->>Room: upsertSession(updatedSession)
    Room-->>App: Flow emits updated TaskOccurrence (instant UI sync)
    Repo->>Alarm: DayPulseWidgetUpdater.updateAllAndSchedule(hasActive)
    Alarm-->>Widgets: updateAll() on DayPulseWidget, SimpleTaskWidget & ComplexTaskWidget
    Note over Alarm: If any Complex task is IN_PROGRESS or PAUSED, schedules 60s refresh tick; otherwise cancels alarm
```

---

## 4. Battery-Friendly Periodic Progress Updates

- **Immediate Action Refresh**: Every mutation from the app, any widget, or a notification triggers `DayPulseWidgetUpdater.updateAllAndSchedule()`.
- **Active-Only 60-Second Tick**: While any Complex task today is `IN_PROGRESS` (accruing Productive Time) or `PAUSED` (accruing Idle Time), `DayPulseWidgetUpdater` schedules a non-exact `AlarmManager.ELAPSED_REALTIME` broadcast 60 seconds ahead to `WidgetRefreshReceiver`.
- **Zero Idle Drain**: Once all tasks are idle (`NOT_STARTED`) or `COMPLETED`, the periodic alarm is cancelled.
- **Midnight & Clock Rollover**: `WidgetRefreshReceiver` listens for `DATE_CHANGED`, `TIME_SET`, and `TIMEZONE_CHANGED` so widgets automatically reset to the new day's occurrences at midnight.
- **Live Theme & Day/Night Sync (`WidgetThemePalette`)**: All three widgets observe `UserPreferencesRepository.settings` and derive Day and Night `ColorProvider(day, night)` palettes directly from the active `CustomThemePreset` (`Primary`, `Secondary`, `Tertiary`) and `ThemeMode` (`SYSTEM`, `DAY`, `NIGHT`). Switching Day/Night mode or creating/applying a custom theme in Settings immediately calls `DayPulseWidgetUpdater.triggerAsyncThemeRefresh()` to restyle every widget on the home screen, while `SYSTEM` mode uses native Glance Day/Night color providers to adapt automatically when Android system dark mode changes.

---

## 5. Key Widget Files

| File | Responsibility |
| :--- | :--- |
| `widget/DayPulseWidget.kt` & `DayPulseWidgetReceiver.kt` | All-tasks-of-today Glance widget (handles both Simple & Complex rows) |
| `widget/SimpleTaskWidget.kt` & `SimpleTaskWidgetReceiver.kt` | Single Simple task Completed / Not Completed toggle widget |
| `widget/ComplexTaskWidget.kt` & `ComplexTaskWidgetReceiver.kt` | Single Complex task Productive/Idle & progress tracker widget |
| `widget/SimpleTaskWidgetConfigActivity.kt` | Contains both `SimpleTaskWidgetConfigActivity` & `ComplexTaskWidgetConfigActivity` |
| `widget/WidgetBindingStore.kt` | Persists `appWidgetId → taskId` mappings in `SharedPreferences` |
| `widget/TaskWidgetActionCallback.kt` | Handles `TOGGLE_DONE`, `START`, `PAUSE`, `RESUME`, `END`, and `Refresh` actions |
| `widget/DayPulseWidgetUpdater.kt` | Refreshes all 3 widget providers & manages the 60s `AlarmManager` schedule |
| `res/xml/*_widget_info.xml` | Provider metadata, cell sizes, resize bounds, and reconfigurable flags |
