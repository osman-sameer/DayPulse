# DayPulse UI/UX Design Approach & Strategy

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

This document outlines the user experience strategy, visual design system, interaction patterns, and cross-surface consistency principles used in **DayPulse**.

---

## 1. Core UX Strategy & Design Principles

DayPulse is designed around five guiding principles tailored for both lightweight daily checklists and deep focus tracking:

1. **Right-Sized Controls per Task Category (`Simple` vs. `Complex`)**
   - **Simple Tasks** (e.g., taking meds, calling a friend, making an appointment) never force timers or progress bars. They present a clean **Done / Not Done** toggle and highlight customizable single or multiple reminder times.
   - **Complex Tasks** (e.g., deep work, study sprints) surface rich execution telemetry: live progress bar, **Productive Time**, **Idle Time** (automatically accrued while paused), **Focus Efficiency %**, and a one-tap **Log Time** dialog for manual adjustments.
2. **Macro-to-Micro Progression (Calendar → Today → Create)**
   - **Tab 1 (`Calendar` — Landing Page)** provides monthly situational awareness and daily agenda review.
   - **Tab 2 (`Today`)** narrows focus to execution, label filtering, grouped lists, and live tracking.
   - **Tab 3 (`Add Task`)** streamlines creation with smart time defaults, quick reminder presets, and adaptive form sections.
3. **Label-First Organization**
   - Tasks are tagged with reusable labels (`Health`, `Work`, `Groceries / Errands`, `Personal`, `Fitness`, `Study`, plus custom labels).
   - On `TodayTasksScreen`, users can filter via horizontal label chips and toggle between **Grouped by Label** sections (default) and a flat chronological **List** view.
4. **Progressive Disclosure**
   - On `AddTaskScreen`, switching between **Simple Task** and **Complex Task** adapts the time inputs (single Scheduled Time vs. Start/End window with target duration), while Repeat frequency chips and Reminder chips expand only when enabled.
   - On `TodayTasksScreen`, Complex task progress bars and Productive/Idle metric chips reveal smoothly via `AnimatedVisibility` once started or logged.
5. **Cross-Surface Parity (App ↔ All 3 Home Screen Widgets ↔ Notifications)**
   - Semantic status colors, label badges, Done/Not Done toggles, and Start/Idle/Resume/End controls stay visually and behaviorally consistent across the main app, the **Today's Tasks** widget, the **Individual Simple Task** widget, the **Individual Complex Task** widget, and Reminder notifications (**Mark Done**).

---

## 2. Information Architecture & User Flows

```mermaid
flowchart LR
    W1[Widget: Today's Tasks] -->|Tap Header| T2[Tab 2: Today]
    W1 -->|Tap + Button| T3[Tab 3: Add Task]
    W2[Widget: Single Simple Task] -->|1-Tap Done / Not Done| SYNC[(Instant Room Sync)]
    W3[Widget: Single Complex Task] -->|Start / Idle / Resume / End| SYNC
    N[Reminder Notification] -->|Mark Done Action| SYNC

    T1[Tab 1: Calendar - Landing] -->|Tap + Add for Date| T3
    T1 -->|Tap Track Live| T2
    T3 -->|Save for Today| T2
    T3 -->|Save for Other Date| T1
```

---

## 3. Visual Design System

Defined in `app/src/main/java/com/daypulse/app/ui/theme/Theme.kt` using **Material 3** with automatic **Light** and **Dark** theme adaptation.

### Semantic Color Palette

| Role | Light Hex | Dark Hex | Usage |
| :--- | :--- | :--- | :--- |
| **Primary (Indigo)** | `#3B5BDB` | `#748FFC` | Primary CTAs, Mark Done (pending), Start button, Focus % pill, scheduled calendar dots |
| **Productive / Active (Emerald Teal)** | `#0CA678` | `#38D9A9` | `IN_PROGRESS` progress bar & border, Productive Time chip, Resume button |
| **Idle / Paused (Warm Amber)** | `#F59F00` | `#FFD43B` | `PAUSED` progress bar & border, Idle Time chip, Pause/Idle toggle, active-day dots |
| **Completed (Forest Green)** | `#2B8A3E` | `#2B8A3E` | `COMPLETED` state, Simple task Done button, 100% progress bar, completed-day dots |
| **Destructive (Rose)** | `#E03131` | `#E03131` | Delete confirmation dialog |
| **Canvas / Surface** | `#F6F8FC` / `#FFFFFF` | `#0B1120` / `#131C31` | Soft slate canvas behind elevated surface cards |

### Personalization Accents (`TaskAccentColors`)

Six accent colors—Indigo (`#3B5BDB`), Teal (`#0CA678`), Violet (`#7950F2`), Tangerine (`#F76707`), Berry (`#E64980`), and Cyan (`#1098AD`)—pair automatically with starter labels and appear on color dots, label pills, and Calendar agenda strips.

---

## 4. Screen-by-Screen UX Breakdown

### Tab 1: Calendar (`CalendarScreen.kt`)

- Monthly grid with **Today** ring, **Selected Date** filled badge, and 3-state status dots (`Scheduled`, `Active`, `Completed`).
- Selected-day agenda cards adapt automatically by category: **Simple** tasks show a single checkmark toggle + reminder count badge; **Complex** tasks show a progress bar (when started) + Start/Pause/Resume quick action.

### Tab 2: Today's Tasks (`TodayTasksScreen.kt`)

- **Hero Summary Card**: Displays overall daily completion `%`, progress bar, `Done` count, `Running` count, and aggregate **Productive** vs. **Idle** time across today's Complex tasks.
- **Label Filter & Grouping Bar**: Horizontal filter chips (`All`, `Health`, `Work`, `Groceries / Errands`, …) paired with a **Grouped / List** toggle.
- **Simple Task Card**: Clean scannable card with Label chip, `Simple` tag, scheduled time, reminder times summary, and a full-width **Mark as Done / Completed (Tap to undo)** button.
- **Complex Task Card**: Elevated card with `Complex` tag, live animated progress bar, **Productive Time** (teal), **Idle Time** (amber), **Focus %** (indigo), **Start / Idle / Resume / End** buttons, and a **Timer** icon opening the manual **Log Time** dialog.

### Tab 3: Add New Task (`AddTaskScreen.kt`)

- Structured into seven clean, scrollable cards:
  1. **Task Category**: Segmented `Simple Task` vs. `Complex Task` selector with contextual description.
  2. **Label**: Multi-choice chips (`Health`, `Work`, `Groceries / Errands`, `Personal`, `Fitness`, `Study`, + custom) and a **+ New Label** dialog.
  3. **Task Details**: Optional Task Name (auto-derived from Description if blank) + Description.
  4. **Date & Time**: `Today`/`Tomorrow` chips, Date picker, and either a single Scheduled Time (Simple) or Start/End Time pickers with live target duration (Complex).
  5. **Reminders**: Switch toggle, quick multi-reminder presets (`1× At time`, `2× 9 AM & 8 PM`, `3× 8 AM, 1 PM, 8 PM`), removable reminder time chips, and **+ Add Custom Reminder Time** picker.
  6. **Recurrence**: Segmented `No Repeat` vs. `Repeat` (`Daily`, `Weekdays`, `Weekends`, `Weekly` Mon–Sun circles, `Monthly`).
  7. **Color Tag** & **Save** CTA.

### Tab 4: Settings (`SettingsScreen.kt`)

- **Profile Hero Card & Display Photo**: Displays an interactive circular `ProfileAvatar` (showing your uploaded/captured photo or initials fallback with a camera badge), saved name, auto-calculated (or manually entered) age, birthday, and daily focus goal over the active theme's `primary → secondary` gradient. The same interactive display photo appears at the top of the **Calendar** landing tab—tapping it on either screen opens the Display Photo picker (**Upload from Gallery** via Android Photo Picker, **Take Photo with Camera** via `FileProvider` with automatic EXIF orientation correction & square cropping, or **Remove**).
- **Daily Summary Notification**: Toggle switch and Material 3 `TimePicker` allowing users to schedule a morning overview notification summarizing all Simple and Complex tasks for the day (plus a **Send Preview Summary Now** button). Tapping the notification launches DayPulse directly onto **Tab 2 (`Today's Tasks`)**.
- **Day & Night Mode Selector**: 3-option Material 3 `SingleChoiceSegmentedButtonRow` (**System**, **Day**, **Night**) that updates `DayPulseTheme` and Android status/navigation bar icon contrast immediately across both `MainActivity` and widget configuration pickers.
- **App Color Themes (Custom Theme Builder)**:
  - Users can create up to **4 user-created custom themes**, each configured by picking **Primary**, **Secondary**, and **Tertiary** colors via an interactive HSV + curated-swatch color picker (`InteractiveColorPickerDialog`) with live `#RRGGBB` hex preview and contrast-safe light/dark Material 3 container derivation.
  - Each custom theme is marked **User Created**, persisted in `SharedPreferences` across restarts, and supports **Apply**, **Set as Default**, and **Delete** (with safe fallback to the saved default or built-in *DayPulse Classic*).
- **Profile Form**: Full Name, Material 3 Birthday `DatePickerDialog` (automatically computing exact age), manual Age fallback when Birthday is unset, Daily Focus Goal, optional local Email, and an explicit **Add / Change Photo** button.

### Animated `+` Speed-Dial FAB (`ExpandableAddFabMenu`), New Task & Rich Text Notes

- **3-Tab Bottom Navigation Bar**: Keeps primary navigation focused on **Calendar**, **Today**, and **Settings**, moving creation flows into an always-accessible expandable floating action button.
- **Animated `+` Speed-Dial Button**: Available on all 3 tabs. Tapping `+` rotates the icon `0° → 45°` with spring physics, fades in a subtle translucent backdrop, and expands two pill-labeled mini FABs:
  1. **New Note** (Pencil icon, `secondary` color) → opens `NoteEditorScreen` with a sticky keyboard-aware formatting toolbar (Undo/Redo, Bold, Italic, Underline, Strikethrough, Highlight, H1/H2, 6 inline Text Colors, Bullet/Numbered/Checklist/Quote blocks, Clear Formatting, Labels, Pinning) plus `NotesListScreen`.
  2. **New Task** (`AddTask` icon, `tertiary` color) → opens `AddTaskScreen` with a Back top bar, pre-filled with the active Calendar/Today date.

---

## 5. Home Screen Widgets UX

- **Today's Tasks Widget (`DayPulseWidget`)**: Mixed list showing Simple rows with a compact **Mark / Done** pill and Complex rows with progress bar, `Prod` / `Idle` summary, and 3 side toggle buttons (`Start/Pause`, `Resume`, `End`).
- **Individual Simple Task Widget (`SimpleTaskWidget`)**: Compact `2 × 2` card that shifts to a soft mint tint (`#ECFDF5`) when completed, anchored by a full-width **Completed / Not Completed** toggle button.
- **Individual Complex Task Widget (`ComplexTaskWidget`)**: `4 × 2` focus dashboard card with Label chip, Status & `%`, `LinearProgressIndicator`, `Prod` / `Idle` / `Focus %` readouts, manual Refresh button, and the 3-button side control cluster.

---

## 6. Accessibility, Ergonomics & System Integration

- **Edge-to-Edge**: Transparent system bars via `enableEdgeToEdge()` with proper `Scaffold` inset handling.
- **Permission Hygiene**: `POST_NOTIFICATIONS` on Android 13+ is requested only when the user actually saves a task with reminders (or loads sample tasks with reminders), never abruptly on cold launch.
- **Reversibility & Confirmation**: Simple tasks undo completion with one tap; Complex tasks restart via **Restart**; destructive deletions require an `AlertDialog` confirmation.
- **Screen Reader Coverage**: Every icon button, reminder chip remove button, and widget toggle provides descriptive `contentDescription` labels.
