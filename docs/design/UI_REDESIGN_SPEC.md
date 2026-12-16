# METIS UI Redesign — Phase 0 Audit & Design Specification

- **Status:** Phase 0 Draft (Docs Only — awaiting approval of Information Architecture & Palette)
- **Baseline:** `origin/main` (`6f99f2f`, including PR #44 branding assets & PR #45 local composer draft)
- **Scope:** UI-only dark-first redesign for Android Jetpack Compose (`minSdk = 26`, `targetSdk = 36`). No behavior, data, schema, or permission changes.

> **Reference Provenance Note:** `C:\antigravity_projects\ui-reference\` was not present on disk during Phase 0 authoring. Layout and interaction patterns in this specification are derived strictly from the six structural patterns defined in the task brief and METIS's own existing contracts (`docs/branding.md`, `docs/contracts/UI_CONTRACT.md`, `docs/PRODUCT_CONTRACT.md`).

---

## 1. Current UI & Navigation Audit

### 1.1 Entry Points & Window Chrome

| Layer | File | Current Implementation | Audit Notes |
|---|---|---|---|
| Activity | `app/src/main/java/dev/metis/agent/MainActivity.kt` | `enableEdgeToEdge()`, `setContent { AgentApp() }` | Clean single-activity Compose root. Reusable as-is. |
| Day XML Theme | `app/src/main/res/values/themes.xml` | `Theme.Material.Light.NoActionBar`, `@android:color/white`, `windowLightStatusBar=true` | **Gap:** Causes white flash on cold start when system is light; must switch to dark plum canvas `#160D13` until Light Mode phase ships. |
| Night XML Theme | `app/src/main/res/values-night/themes.xml` | `Theme.Material.NoActionBar`, `@android:color/black`, `windowLightStatusBar=false` | Update `windowBackground` to `#160D13` so launch matches Compose canvas. |
| Root Composition | `app/src/main/java/dev/metis/agent/presentation/navigation/AgentApp.kt` | Checks `metis.welcome` (`welcomeCompleted`); renders `WelcomeScreen` or `MetisAppShell`; wires `ShellViewModel`, `RequestViewModel`, `RecordsViewModel`, `READ_CONTACTS` launcher, and local `draftState` (`rememberSaveable`). | **Reusable:** All ViewModel wiring, permission launchers, `draftState` hoisting, and `ConversationOrigin` capture stay intact. |
| First-Run Welcome | `app/src/main/java/dev/metis/agent/presentation/navigation/WelcomeScreen.kt` | `welcome_screen`, `R.drawable.metis_welcome_landscape`, translucent cards, `MetisOrb(88.dp)`, `"Get started"` (`welcome_start`). | Refresh with plum-lime tokens and PR #44 mascot while keeping `welcome_screen` / `welcome_start` tags and `WelcomeContrastTest`. |

### 1.2 Navigation Shell & Paths

- **`MetisAppShell` (`MetisAppShell.kt`):**
  - Width `< 840.dp`: `ModalNavigationDrawer` (`280.dp`, `testTag("navigation_drawer")`).
  - Width `>= 840.dp`: collapsible `PermanentDrawerSheet` (`280.dp`, `testTag("navigation_sidebar")`).
  - `MetisTopBar`: hamburger button (`testTag("open_navigation")`), title + subtitle (`testTag("screen_title")`), and `MoreVert` overflow menu (`"New chat"`).
  - `MetisNavigation`: 10-item flat `Column` (`"M E T I S"`, `"New chat"` `PrimaryButton` with `testTag("new_chat")`, and `Workspace.entries` `NavigationDrawerItem`s tagged `workspace_<NAME>`).
  - Persistent bottom `MetisComposer` (`800.dp` max width) visible across **all 10 workspaces** and the `privacyOpen` overlay.
  - Confirmation `AlertDialog` for `"New chat"` (`testTag("confirm_new_chat")`) when turns or draft exist; blocked while `request.accepting`.
- **`ShellViewModel` & `ShellUiState` (`ShellViewModel.kt`, `ShellDestination.kt`):**
  - Legacy `ShellDestination` enum (`TODAY`, `PLAN`, `AGENT`, `TIMELINE`, `YOU`) is retained for `SavedStateHandle` persistence and mapped 10-to-5 in `Workspace.destination()`, plus referenced by `FoundationRecords`.
  - `composerOpen` (`openComposer()` / `closeComposer()`) in `ShellUiState` is currently unused in `MetisAppShell`, though kept for `ShellStateTest` / `handlesBack`.
  - **Back Priority (`BackHandler` -> `ShellViewModel.goBack()`):** Close modal drawer -> dismiss `composerOpen` -> close `privacyOpen` -> clear `selectedEntity` -> return to `Workspace.CHAT` -> system back.
  - **Cross-workspace Submit:** Submitting from any workspace records `ConversationOrigin(workspace, selectedEntity)`, clears draft, and switches to `Workspace.CHAT`.

### 1.3 Inventory of Current Screens, Overlays & Dialogs

| Route / Surface | File(s) | Current UI Structure | Dialogs / Overlays / Sub-views | Reusability |
|---|---|---|---|---|
| `Workspace.CHAT` ("METIS") | `ChatWorkspace.kt`, `TaskRequestActions.kt` | `LazyColumn(testTag("chat_messages"))`; `ChatGreeting` (`MetisOrb(96.dp)`, time-of-day text, 2 starter `OutlinedButton`s); user `primaryContainer` bubble; agent text + `TaskRequestActions` (10 proposal cards + `"Undo accepted action"`) + inline choice/contact permission buttons + `"Action receipt"` `MetisCard`s; `"New message ↓"` button. | `VoicePurpose` `AlertDialog` (in `MetisComposer.kt`). | **High:** `LazyColumn` scroll/new-message logic, `TaskRequestActions`, `ProposalDisplay` wiring, inactive-turn guards, and all `testTag`s. |
| `Workspace.TODAY` ("Today") | `WorkspacePage.kt` (`TodayWorkspace`), `SavedRecords.kt`, `FoundationRecords.kt`, `PlanningRecords.kt` | `Column + verticalScroll`; date header; open task count card; `"Up next"` `ScheduleBlock`; `"Due today & overdue"` / `"All tasks"` toggle (`all_tasks_filter`); task cards with inline `"Task details"`; link card to `Plan`; focus sessions list. | Inline entity expansion (`selectedEntity`). | **High logic, Low layout:** Reuse `RecordsUiState` filtering & `all_tasks_filter` semantics; replace outer `verticalScroll` `Column` with `LazyColumn`. |
| `Workspace.HABITS` ("Habits") | `HabitWorkspace.kt`, `HabitContributionWorkspace.kt` | 7-day `FilterChip` row + manual `yyyy-MM-dd` backfill; expected habit `Checkbox` rows; mood 1–5 chips + note + `"Save check-in"`; `"New habit"` form; active/archived `HabitCard`s; 53-week `Canvas` heatmap + streaks + rules toggle + legend + selected-day card. | Delete habit `AlertDialog` (`habit_confirm_delete`). | **High:** `HabitCheckinViewModel`, `HabitContributionViewModel`, accessible `Canvas` heatmap with dot patterns (`HabitContributionWorkspace.kt`), and all tags. |
| `Workspace.PLAN` ("Plan") | `WorkspacePage.kt`, `CalendarWorkspace.kt`, `SavedRecords.kt`, `FoundationRecords.kt` | Month grid (`Previous`/`Next`, 7-col `TextButton`s `calendar_day_<date>`); `"Add event"`; day events `ScheduleBlock` + overlap errors + Edit/Delete; `"Plan my day/evening"` buttons; all schedule blocks + `"Review reminder for this block"`; inactive reminders/routines; `"All tasks"` list. | Add/Edit event `AlertDialog`; Delete event `AlertDialog`; `CalendarConflictDialog` (with `LocalDensity` override). | **High:** `CalendarEditorViewModel`, `CalendarWorkspace` overlap/conflict dialogs, `ScheduleRecords`, `all` `testTag`s. |
| `Workspace.MEMORY` ("Memory") | `MemoryWorkspace.kt`, `MemoryOriginFilter.kt`, `MemoryEditDialogs.kt` | `"Add memory"`, `"Review expired memories"`, search `OutlinedTextField`, origin filter `DropdownMenu`, `MetisCard` list with ranking scores, metadata, expiry, edit/delete buttons. | Add/Edit `AlertDialog` (with Type/Retention/Importance menus); Delete / Expired batch delete `AlertDialog`. | **High:** `MemoryEditorViewModel`, search/filter state, privacy notices, dialogs; convert list to `LazyColumn`. |
| `Workspace.PEOPLE` ("People") | `WorkspacePage.kt`, `ContactLookupPanel.kt` | `ContactLookupPanel` (`contact_query`, `find_contact`, `READ_CONTACTS` rationale/permission/ambiguity/resolved transient UI) + saved encrypted `SavedPerson` cards with inline `"View saved details"`. | Inline `ContactLookupUiState` card states. | **High:** Privacy-redacted semantics in `ContactLookupPanel` (`editableText = "•••"`, `toString()` redaction) must stay untouched. |
| `Workspace.PROJECTS_GOALS` | `WorkspacePage.kt`, `PlanningRecords.kt` | `EmptyState` or `MetisCard` per `SavedProject` / `SavedGoal` with status and linked task titles. | None. | **Medium:** Consolidate into `Tasks` tab segment (`Projects`) + Drawer link. |
| `Workspace.INSIGHTS` | `WorkspacePage.kt`, `TrendsWorkspace.kt`, `BehavioralReflectionWorkspace.kt` | Window chips (`30/60/90 days`), `LinearProgressIndicator` bars, weekday stats, associations, 30d evolution, `"Gentle observations"` switch & dismissible cards; Behavioral Reflection consent switch, Today/Week triggers, saved summaries. | Delete saved reflections `AlertDialog`. | **High:** `TrendsViewModel`, `BehavioralReflectionViewModel`, consent & zero-inference disclaimers. |
| `Workspace.ACTIVITY` | `WorkspacePage.kt`, `EventTimeline.kt`, `TaskActionHistory.kt`, `ReminderWorkspace.kt`, `DecisionHistory.kt` | 4 vertical `FilterChip`s (`Timeline`, `Task actions`, `Reminders`, `Decisions`) inside one `MetisCard` switching 4 sub-views with expandable audit/explanation rows & retry/cancel/undo buttons. | None. | **Medium-High:** ViewModels & data models are reusable; sub-view rows need proper cards, horizontal scrollable filter chips, and `LazyColumn`. |
| `Workspace.SETTINGS` | `WorkspacePage.kt`, `PreferenceRecords.kt`, `VoiceSettingsWorkspace.kt`, `ProactiveWorkspace.kt`, `DisciplineBackupWorkspace.kt`, `TimetableWorkspace.kt`, `StorageDeveloperTools.kt` | `ProfileCard`, `PreferenceRecords`, `VoiceSettingsWorkspace`, `ProactiveWorkspace`, `DisciplineBackupWorkspace`, `TimetableWorkspace`, `"Privacy & data"` card (`open_privacy` -> `privacyOpen` full-page view), debug `StorageDeveloperTools` (no-op in release). | 3 backup `AlertDialog`s (`ExportPasswordDialog`, `ImportPasswordDialog`, `ImportPreviewDialog`); Timetable validation/confirm `AlertDialog`; SAF pickers. | **Medium:** Restructure into Settings Profile Card + grouped rounded settings rows with sheets/dialogs for sub-sections while keeping existing ViewModels and SAF launchers. |

### 1.4 Current Theme & Design-System Component Audit

- **Theme (`AgentTheme.kt`, `MetisComponents.kt`):**
  - Cold-blue Material 3 palettes (`AgentLightColors`: `#285BDA` / `#F7F9FE`; `AgentDarkColors`: `#AAC7FF` / `#091321`), completely disconnected from PR #44 branding (`#2A1A25` Dark Plum, `#A5B717` Mascot Lime in `docs/branding.md` and `res/values/ic_launcher_colors.xml`).
  - `MetisTokens.colors` hardcodes semantic `success`/`warning`/`orbCore`/`orbGlow` outside `CompositionLocal`, requiring recomposition checks via luminance heuristic.
  - `AgentTypography` uses system `FontFamily.SansSerif` with fixed `lineHeight = size + 8` and lacks `titleMedium`/`titleSmall`/`labelMedium`/`labelSmall` customization.
  - `AgentShapes` defines `16/18/20/24.dp`. `AgentSpacing` defines `4/8/12/16/20/24/32/40/48.dp`.
- **Shared Components (`presentation/designsystem/`):**
  - **Keep & Restyle:** `PrimaryButton`, `SecondaryButton`, `AgentIconButton`, `AgentComposer` (+ `ComposerState`), `ActionProposal` (+ `ProposalDisplay`), `ActionReceipt` (+ `ReceiptDisplay`), `ConfirmationSheet` (currently unused in production routes; keep available for R2/R3 modal review), `TaskRow`, `ScheduleBlock`, `MemoryRow`, `TimelineRow`, `EmptyState`, `LoadingState`, `ErrorState`, `PermissionExplainer`, `MetisCard`, `MetisSectionHeader`.
  - **Replace / Upgrade:** `MetisOrb` (replace abstract arcs on greeting/profile with official PR #44 mascot asset while keeping lightweight animated pulse for busy/listening states), `MetisIcons` (expand beyond 3 icons with consistent rounded vector icons to reduce reliance on mismatched filled `Icons.Default.*`), and `WorkspacePage`'s monolithic `verticalScroll` `Column` (migrate to per-screen `LazyColumn` with stable keys).

---

## 2. Information Architecture (IA)

### 2.1 Evaluation of Proposed Layout vs. METIS Constraints

The proposed structure is:
- **Bottom Tabs (4):** `Chat | Plan (timetable, calendar) | Tasks | History (daily productivity, to come)`
- **Left Drawer:** `recent conversations, pinned tasks, settings, new chat`

Evaluating this against METIS's verified capabilities and invariants reveals three critical constraints:

1. **Temporary Chat vs. "Recent Conversations":** Per `UI_CONTRACT.md` and `R.string.draft_privacy`, METIS conversations are **strictly temporary and in-memory only** — submitted requests and responses are never persisted to Room or `SavedStateHandle`. Under the **UI-only constraint** (no data/schema changes), the drawer **cannot** show persisted past conversations. Instead, the drawer displays an honest **Current Session** item (`"Temporary chat · N turns"` or `"New session"`), preserving privacy truthfulness while reserving a clear slot if opt-in encrypted session history is ever added in a future data milestone.
2. **Orphaned Workspaces (`Memory`, `People`, `Projects & Goals`, `Habits`, `Insights`):** Collapsing 10 drawer entries into 4 bottom tabs leaves `Memory`, `People`, `Projects & Goals`, `Habits`, and `Insights` unmapped unless explicitly placed.
   - `Habits` daily check-ins belong naturally inside **`Tasks`** (actionable today), while the 53-week heatmap, streaks, trends, and reflections belong inside **`History`** (daily productivity & past outcomes).
   - `Projects & Goals` works both as a **`Tasks`** segment (`Projects`) and a drawer jump target.
   - `Memory`, `People`, and `Privacy & Access` have no direct home in the 4 tabs; placing them in a compact **"Knowledge & Context"** group inside the Drawer keeps 100% of METIS features 1–2 taps away without crowding the bottom tab bar beyond 4 destinations.
3. **Global Composer & `ConversationOrigin` Compatibility:** Existing `NavigationShellTest` asserts `composer_input` is present on every top-level destination and `AgentApp` captures `ConversationOrigin(workspace, selectedEntity)` when submitting from non-chat tabs. Keeping a compact single-line pill composer docked directly above the 4-tab bar across all 4 top-level tabs (auto-hiding the tab bar while the IME is open, and collapsing on short landscape viewports `< 480.dp` height) satisfies both the chat-first aesthetic and existing test contracts.

### 2.2 Recommended Final Information Architecture

Adopt **one unified 4-tab + contextual drawer architecture**:

| Surface | Destination / Section | Mapped Existing METIS Features & ViewModels |
|---|---|---|
| **Tab 1: `Chat`** *(Default)* | `Workspace.CHAT` | `ChatWorkspace`: centered mascot empty state, greeting, 2 starter chips, `LazyColumn` turns, inline `ActionProposal` cards, `ActionReceipt` cards, prominent inline `Undo`, clarification & contact-choice buttons, `MetisComposer` (pill composer + `+` local quick-actions sheet + voice). |
| **Tab 2: `Plan`** | `Workspace.PLAN` | Segmented sub-views: **`Calendar`** (`CalendarWorkspace` month grid, add/edit/delete events, conflict warnings) · **`Timetable`** (active imported `TimetableRepository` weekly blocks & routine rules preview + jump to Settings SAF import) · **`Planner`** (`ScheduleRecords` `"Plan my day"` / `"Plan my evening"`, accepted blocks with `"Review reminder"`, `FoundationRecords(PLAN)` reminders/routines). |
| **Tab 3: `Tasks`** | `Workspace.TODAY` / `HABITS` / `PROJECTS_GOALS` | Segmented sub-views: **`Today`** (`TodayWorkspace` due today & overdue, `"Up next"` block, open count) · **`All`** (`TaskRecords` all saved tasks + `"Task details"` + prerequisites) · **`Habits`** (`HabitWorkspace` today/7-day check-in ticks, mood 1–5, manage/create habits) · **`Projects`** (`PlanningRecords` projects & goals + linked tasks). |
| **Tab 4: `History`** | `Workspace.ACTIVITY` / `INSIGHTS` | Segmented sub-views: **`Actions`** (`EventTimeline` w/ audit trails, `TaskActionHistory` w/ prominent **Undo**, `ReminderWorkspace` w/ retry/cancel, `DecisionHistory`) · **`Productivity`** (`HabitContributionSection` 53-week heatmap & streaks, `TrendsWorkspace` 30/60/90d charts, `BehavioralReflectionWorkspace` opt-in reviews — structured for future daily productivity metrics). |
| **Left Drawer** (`MetisDrawer`) | Brand header + Sections + Footer | **Header:** PR #44 mascot + `METIS` + `"On-device · Private"` badge.<br>**Session:** `Current temporary chat` (`N turns · Not saved to disk`).<br>**Pinned & Active Tasks:** Top 3–5 open/due-today tasks from `RecordsUiState.tasks` (tap navigates to `Tasks` or prefills task action).<br>**Knowledge & Context:** `Memory` (`MemoryWorkspace`), `People` (`PeopleWorkspace` + `Find contact`), `Projects & Goals`, `Privacy & Access` (`privacyOpen`).<br>**Footer:** Settings gear button (**bottom-left**, `48.dp`) + `+ New chat` lime pill (**bottom-right**, `48.dp`).<br>*Note: On wide screens (`>= 840.dp`), the collapsible `280.dp` sidebar hosts the 4 primary tabs + Pinned/Context links + Footer, eliminating the bottom bar.* |
| **Secondary Full Screens** *(Push from Drawer, hides Bottom Tab Bar)* | `Memory`, `People`, `Settings`, `Privacy & Access` | Top bar swaps drawer icon for **Back (`<-`)** (`handlesBack` / `goBack()`). `Settings` renders `ProfileCard`, grouped rounded rows for Preferences, Timetable Import/Undo, Speech Input, Proactive Updates, Encrypted Discipline Backup, Privacy & Access, Debug Tools, and warm-red destructive rows for existing deletion flows (expired memories, saved reflections). |

### 2.3 Proposal, Accept, Receipt & Undo Prominence Rules

- **Never collapse proposals into menus or tiny text.** Active proposals render inside a dedicated high-contrast `surface2` (`#2A1A25`) card with a `4.dp` left Mascot Lime (`#A5B717`) accent strip, `1.5.dp` `outline`/`primary` border, explicit Risk badge (`R1 · Local`, `R2 · External`, `R3 · Permanent`), expiry timer, and full-height (`>= 48.dp`) primary lime **`Accept proposal`** + outlined **`Cancel`** buttons.
- **Unmistakable Receipts & Undo:** Executed turns show an immediate semantic status badge (`Completed · Verified` in `successContainer`, `Opened another app` in `warningContainer`, `Failed` in `errorContainer`). Whenever `receipt.outcome.undo == LOCAL_REVISION_CHECKED` (or in `History -> Actions` and `Timetable` undo), an explicit outlined pill **`Undo`** button (`>= 48.dp` target) sits directly inside the receipt card.
- **Retired Turn Safety:** When superseded or dismissed, proposal/undo buttons become clearly disabled (`"Accept unavailable"` / `"Undo unavailable"`) with explicit `Inactive` caption; `New chat` remains guarded while `request.accepting == true`.

---

## 3. Design Tokens & Compose Theme Architecture

### 3.1 Dark-First Plum & Lime Color Palette (Default)

Anchored to `METIS_COLOR_PLUM_BACKGROUND` (`#2A1A25`) and `METIS_COLOR_LIME_MASCOT` (`#A5B717`). All contrast ratios below were verified via W3C WCAG 2.1 relative luminance calculations.

| Token Name | Material 3 / Extension Role | Hex | Usage | Verified Contrast |
|---|---|---|---|---|
| `metisBackground` | `background` | `#160D13` | Root app canvas (deep plum-night) | Primary text `16.71:1`, Lime `8.52:1` |
| `metisSurface1` | `surface`, `surfaceContainerLow` | `#20131C` | Drawer sheet, bottom tab bar, low cards | Primary text `15.70:1`, Lime `8.01:1` |
| `metisSurface2` | `surfaceContainer` (**Brand Base**) | `#2A1A25` | Proposal cards, settings groups, pill composer, greeting medallion | Primary text `14.45:1`, Lime `7.37:1` |
| `metisSurface3` | `surfaceContainerHigh` | `#362330` | Dialogs, bottom sheets, secondary icon wells, hover states | Primary text `12.77:1`, Lime `6.52:1` |
| `metisSurfaceHighest` | `surfaceVariant`, `surfaceContainerHighest` | `#422C3B` | Chips, nested badges, inactive input tracks | Secondary text `6.72:1` |
| `metisSurfaceLowest` | `surfaceContainerLowest` | `#11090E` | Recessed wells, scrims | Primary text `> 17:1` |
| `metisTextPrimary` | `onBackground`, `onSurface` | `#F5EEF2` | Primary headings, chat copy, labels | `16.71:1` (bg), `14.45:1` (S2) |
| `metisTextSecondary` | `onSurfaceVariant` | `#C9B8C3` | Metadata, subtitles, inactive nav labels | `10.11:1` (bg), `8.74:1` (S2), `6.72:1` (S_var) |
| `metisAccent` | `primary`, `surfaceTint` (**Brand Lime**) | `#A5B717` | Primary CTAs, send circle, active indicator text, brand highlights | `8.52:1` (bg), `8.01:1` (S1), `7.37:1` (S2), `6.52:1` (S3) |
| `metisOnAccent` | `onPrimary` | `#160D13` | Ink/icons inside lime pills & send button | `8.52:1` on `#A5B717` |
| `metisAccentContainer` | `primaryContainer` | `#363E16` | Selected bottom-tab pill, R1 badge fill | `onPrimaryContainer` `9.01:1` |
| `metisOnAccentContainer` | `onPrimaryContainer` | `#E2EE7A` | Selected tab label/icon, badge text | `9.01:1` on `#363E16` |
| `metisSecondary` | `secondary` | `#DFC4D6` | Soft plum accent links/icons | `onSecondary` (`#2A1A25`) `10.22:1` |
| `metisSecondaryContainer` | `secondaryContainer` | `#3D2736` | User message bubble, selected calendar day, drawer item pill | `onSecondaryContainer` (`#F5EEF2`) `11.93:1` |
| `metisTertiary` | `tertiary` | `#E2B4CA` | Orchid accent for charts/habit distinction | `onTertiary` (`#2E1422`) `9.37:1` |
| `metisTertiaryContainer` | `tertiaryContainer` | `#4E2A3D` | Heatmap level 1, subtle highlights | `onTertiaryContainer` (`#FCD9EA`) `9.44:1` |
| `metisOutline` | `outline` | `#947D8B` | Input borders, outlined button borders, inactive icons (`>= 3:1`) | `5.05:1` (bg), `4.75:1` (S1), `4.37:1` (S2), `3.87:1` (S3) |
| `metisOutlineVariant` | `outlineVariant` | `#4E3746` | Decorative `1.dp` card borders & row hairlines only | `1.67:1` (S1), `1.54:1` (S2) — decorative only |
| `metisError` | `error` | `#F28B82` | Errors, conflict badges, warm-red destructive settings row | `7.98:1` (bg), `7.50:1` (S1), `6.91:1` (S2) |
| `metisOnError` | `onError` | `#3B0907` | Text/icon on error fill | `7.16:1` on `#F28B82` |
| `metisErrorContainer` | `errorContainer` | `#5C1B19` | Destructive icon well, failed receipt badge | `onErrorContainer` (`#FFDAD6`) `10.00:1` |
| `metisSuccess` *(ext)* | `MetisColors.success` | `#7DD89B` | Verified completion, active checkmarks | `11.05:1` (bg), `9.56:1` (S2) |
| `metisSuccessContainer` *(ext)* | `MetisColors.successContainer` | `#164528` | `"Completed · Verified"` pill (`onSuccessContainer` `#B4F2C6`) | `8.59:1` |
| `metisWarning` *(ext)* | `MetisColors.warning` | `#F4BD6F` | R2 external handoff, approximate reminder notice | `11.22:1` (bg), `9.71:1` (S2) |
| `metisWarningContainer` *(ext)* | `MetisColors.warningContainer` | `#4E350B` | Warning pill fill (`onWarningContainer` `#FFE0B0`) | `9.00:1` |
| `metisInverseSurface` | `inverseSurface` / `inverseOnSurface` / `inversePrimary` | `#F5EEF2` / `#160D13` / `#525E00` | Snackbars / inverse highlights | `16.71:1` text, `6.21:1` inversePrimary |
| `metisOrbCore` / `metisOrbGlow` | `MetisColors.orbCore` / `orbGlow` | `#A5B717` / `#6E7D10` | Mascot active halo & voice waveform pulse | Decorative |

> **Border Contrast Rule:** All interactive boundaries (`OutlinedTextField`, composer pill, `SecondaryButton`, active checkboxes, switches) MUST use `metisOutline` (`#947D8B`, `>= 3.87:1`). `metisOutlineVariant` (`#4E3746`) is strictly for decorative dividers and subtle card strokes.

#### Planned Light Mode (Later Phase — Post-PR 6)

Dark mode ships first (`AgentTheme(darkTheme = true)` default during Phases 1–6). In the subsequent Light Mode phase, `METIS_COLOR_LIME_MASCOT` (`#A5B717`) cannot be used directly for text/icons on white (`2.24:1` fails AA); Light Mode will pair warm plum-tinted white (`background = #FCF7FA`, `surface1 = #FFFFFF`, `surface2 = #F5ECF2`, `surface3 = #EDE0E9`, `onSurface = #23131E` at `16.75:1`, `onSurfaceVariant = #5F4957` at `7.69:1`, `outline = #7F6876` at `4.78:1`, `error = #B3261E` at `6.17:1`) with an accessible darkened olive-lime `primary = #586400` (`6.49:1` on `#FFFFFF`, `5.61:1` on `#F5ECF2`, `onPrimary = #FFFFFF` `6.49:1`) while keeping the `#2A1A25`/`#A5B717` mascot badge intact.

### 3.2 Bundled Open-Licensed Typography & APK Size Impact

- **Constraint Check:** `AndroidManifest.xml` declares zero `INTERNET` permission. Downloadable fonts (`GoogleFonts` GMS provider) are strictly prohibited. All font files must be bundled offline in `app/src/main/res/font/`.
- **Selected Typefaces (SIL Open Font License 1.1):**
  1. **UI Sans — Plus Jakarta Sans** (`SIL OFL 1.1`): Clean geometric sans with generous x-height and open counters that match METIS's rounded surfaces. Bundle 3 static weights (`plus_jakarta_sans_regular.ttf` 400, `plus_jakarta_sans_medium.ttf` 500, `plus_jakarta_sans_semibold.ttf` 600) to avoid variable-font axis quirks across API 26–36.
  2. **Greeting Serif (Optional Display Accent) — Instrument Serif** (`SIL OFL 1.1`): Bundle `instrument_serif_regular.ttf` exclusively for the single-line empty-chat greeting and welcome headline (`greetingDisplay`). Never use serif for dense lists, numbers, or proposals.
- **APK Size Impact:**
  - `Plus Jakarta Sans` (3 static TTFs @ ~95 KB each): ~285 KB uncompressed
  - `Instrument Serif` (`Regular.ttf`): ~45 KB uncompressed
  - **Total raw asset addition:** ~330 KB (**~190–220 KB compressed in APK/AAB**, < 0.25 MB). Exact before/after delta on `assembleRelease` APK will be logged in PR 1.

| Scale Token | Font Family | Size | Line Height | Weight | Tracking | Primary Usage |
|---|---|---|---|---|---|---|
| `metisText.greetingDisplay` *(ext)* | `InstrumentSerif` | `32.sp` | `38.sp` | `Normal` (400) | `-0.2.sp` | Empty chat greeting (`"Good evening."`), welcome hero |
| `displaySmall` | `PlusJakartaSans` | `28.sp` | `36.sp` | `SemiBold` (600) | `-0.2.sp` | Welcome brand lockup |
| `headlineMedium` | `PlusJakartaSans` | `24.sp` | `32.sp` | `SemiBold` (600) | `0.sp` | Screen subheaders |
| `titleLarge` | `PlusJakartaSans` | `18.sp` | `26.sp` | `SemiBold` (600) | `0.sp` | Top bar title, card headers, proposal titles |
| `titleMedium` | `PlusJakartaSans` | `16.sp` | `24.sp` | `SemiBold` (600) | `0.1.sp` | Section titles, drawer group items, settings titles |
| `titleSmall` | `PlusJakartaSans` | `14.sp` | `20.sp` | `Medium` (500) | `0.1.sp` | Sub-headers, chip group titles |
| `bodyLarge` | `PlusJakartaSans` | `16.sp` | `24.sp` | `Normal` (400) | `0.15.sp` | Chat bubbles, composer input, primary descriptions |
| `bodyMedium` | `PlusJakartaSans` | `14.sp` | `20.sp` | `Normal` (400) | `0.15.sp` | Task metadata, proposal details, explanations |
| `bodySmall` | `PlusJakartaSans` | `12.sp` | `18.sp` | `Normal` (400) | `0.2.sp` | Timestamps, privacy captions, inactive warnings |
| `labelLarge` | `PlusJakartaSans` | `14.sp` | `20.sp` | `SemiBold` (600) | `0.1.sp` | Pill buttons, `METIS` turn label, active tab pill |
| `labelMedium` | `PlusJakartaSans` | `12.sp` | `16.sp` | `Medium` (500) | `0.4.sp` | Bottom tab labels, risk badges, section overlines |
| `labelSmall` | `PlusJakartaSans` | `11.sp` | `16.sp` | `Medium` (500) | `0.4.sp` | Calendar weekday header, heatmap legend |

### 3.3 Spacing, Radii, Elevation & Motion Tokens

| Category | Token | Value | Usage |
|---|---|---|---|
| **Spacing (`MetisSpacing`)** | `micro` / `tiny` / `small` / `medium` | `2.dp` / `4.dp` / `8.dp` / `12.dp` | Hairline offsets, badge gaps, row inner spacing, stack gaps |
| | `screen` / `roomy` / `large` / `xl` | `16.dp` / `20.dp` / `24.dp` / `32.dp` | Screen gutters, card inner padding, section breaks |
| | `touchTarget` / `composerMin` / `tabBarHeight` | `48.dp` / `52.dp` / `76.dp` | Minimum interactive target, composer pill height, bottom bar height |
| | `drawerWidth` / `maxChatWidth` / `maxWorkspaceWidth` | `300.dp` (modal) / `280.dp` (rail) / `760.dp` / `1080.dp` | Drawer width, wide-screen readability caps |
| **Radii (`MetisRadii` / `Shapes`)** | `xs` / `sm` / `md` / `lg` / `xl` / `pill` | `8.dp` / `12.dp` / `16.dp` / `20.dp` / `24.dp` / `50%` | Heatmap cells / nested chips / settings cards / bubbles & proposals / sheets / composer, buttons, active tab pill |
| **Elevation (`MetisElevation`)** | `flat` / `card` / `floating` / `modal` | `0.dp` / `0.dp` (`1.dp` hairline) / `2.dp` / `4.dp` | No heavy shadows; depth comes from `Background -> Surface 1 -> 2 -> 3` |
| **Motion (`MetisMotion`)** | `instant` / `fast` / `standard` / `emphasized` / `pulse` | `0ms` / `120ms` / `200ms` / `280ms` / `1600ms` | Reduced motion / press & pill / tab crossfade & card expand / drawer & sheet / active mascot pulse (`ANIMATOR_DURATION_SCALE` checked) |

### 3.4 Compose Theme File Layout (`MaterialTheme` Extensions)

All design tokens live in `app/src/main/java/dev/metis/agent/presentation/designsystem/`:

- `MetisColorScheme.kt`: `MetisColors` `@Immutable` data class (`success`, `onSuccess`, `successContainer`, `onSuccessContainer`, `warning`, `onWarning`, `warningContainer`, `onWarningContainer`, `surface1`, `surface2`, `surface3`, `orbCore`, `orbGlow`), `MetisDarkColorScheme`, `LocalMetisColors`, plus documented `MetisLightColorScheme` target stub for post-PR 6.
- `MetisTypography.kt`: `MetisSansFontFamily`, `MetisGreetingFontFamily`, `MetisTextExtensions` (`greetingDisplay`, `monoTimestamp`), `MetisTypography`, `LocalMetisTextExtensions`.
- `MetisShapes.kt`: `MetisShapes`, `MetisSpacing`, `MetisRadii`, `MetisElevation`, `MetisMotion`, `LocalMetisSpacing`, `LocalMetisRadii`, `LocalMetisMotion`.
- `AgentTheme.kt`: Retains `AgentDarkColors` / `AgentSpacing` / `AgentTheme(...)` public symbols (updating `AgentTheme` default `darkTheme: Boolean = true` during dark-first Phases 1–6) and adds `ReadOnlyComposable` extensions on `MaterialTheme`:
  - `MaterialTheme.metisColors`
  - `MaterialTheme.metisSpacing`
  - `MaterialTheme.metisRadii`
  - `MaterialTheme.metisMotion`
  - `MaterialTheme.metisText`

---

## 4. Component Specification & Cross-Cutting States

### 4.1 Core Component Matrix

| Component | Structure & Visual Rules | Key States & Semantics |
|---|---|---|
| **`MetisTopBar`** | Height `64.dp`, `background` `#160D13`. **Left:** `48.dp` circular `surface2` button (Drawer icon on root tabs, Back `<-` on Drawer-pushed routes `Memory`/`People`/`Settings`/`Privacy`). **Title:** Single concise title (`titleLarge`) + optional compact subtitle pill (`"Temporary"` on Chat). **Right:** 1–2 round `48.dp` `surface2` icon buttons (`Chat`: Privacy Shield + New Chat `+`; `Plan`/`Tasks`: Add/Filter shortcut). | **Loading:** New Chat disabled when `request.accepting`. **Long text:** `maxLines = 1, overflow = Ellipsis` on title while keeping `testTag("screen_title")`. **200% font:** Uses `minHeight = 64.dp` `defaultMinSize` so title grows vertically without clipping. **Small/Landscape:** Drops subtitle on `< 360.dp` width or `< 480.dp` height. |
| **`MetisDrawer` & `MetisDrawerItem`** | Modal (`300.dp`, `surface1` `#20131C`, rounded end `24.dp`) on `< 840.dp`; collapsible `PermanentDrawerSheet` (`280.dp`) on `>= 840.dp`. **Top:** Mascot + `METIS` + `"On-device · Private"`. **Body (`LazyColumn`):** Current temporary session pill, Pinned & Due Tasks (up to 5), Knowledge & Context rows (`Memory`, `People`, `Projects & Goals`, `Privacy & Access`). **Footer:** `Settings` gear icon bottom-left (`48.dp`) + `+ New chat` lime pill bottom-right (`48.dp`). Each `MetisDrawerItem` is `minHeight = 48.dp`, `14.dp` radius, `secondaryContainer` `#3D2736` active fill. | **Empty:** Shows `"No open pinned tasks"` muted hint instead of blank space. **Loading:** Shows inline subtle spinner row for tasks. **Error:** Non-blocking `"Saved tasks unavailable"` row with retry. **Long text / 200% font:** Task titles wrap up to 2 lines; drawer body scrolls independently while header & footer stay pinned. **Small/Landscape:** Footer stays visible above navigation bar insets. |
| **`MetisMessageBubble`** | **User:** Right-aligned (`widthIn(max = 312.dp)` phone / `560.dp` tablet), `secondaryContainer` (`#3D2736`), rounded `20.dp` (bottom-end `6.dp`), `bodyLarge` `#F5EEF2`, optional `"From <Workspace>"` overline chip. **Agent:** Left-aligned editorial column (`widthIn(max = 760.dp)`), `20.dp` METIS mascot badge + `"METIS"` `labelLarge` lime header + selectable `bodyLarge` (`error` tint when `FAILED`), inactive notice if superseded. | **Empty:** Guarded (blank messages blocked from submit). **Loading:** Adjacent active turn row shows pulsing `MetisOrb` + `LiveRegionMode.Polite` status (`"METIS is working…"` / `"Verifying your action…"`). **Error:** Error icon + `#F28B82` text (never color alone). **Long text / 200% font:** Full text wrapping inside `SelectionContainer`, zero horizontal overflow. **Small/Landscape:** Max width percentage (`85%`) prevents edge crowding. |
| **`MetisProposalCard` (+ Receipt & Undo)** | **Proposal:** `surface2` `#2A1A25`, `20.dp` radius, `4.dp` lime left bar, `1.5.dp` `outline` border (`primary` when active). Header (`titleLarge`) + Risk pill (`R1`/`R2`/`R3`). Structured detail lines + `Reason` + expandable `Evidence`. Full-width `48.dp` lime **`Accept proposal`** + outlined **`Cancel`** buttons. **Receipt:** `surface2` card with semantic pill (`Completed · Verified` green / `Handoff` amber / `Failed` red) + timestamp + prominent **`Undo`** outlined pill (`48.dp`) when reversible. | **Loading (`busy`):** `Accept` shows inline `CircularProgressIndicator` + `stateDescription = "Working"`; `Cancel` disabled. **Error / Unavailable:** `canAccept == false` surfaces inline `#F28B82` warning; retired/inactive turns dim borders to `outlineVariant`, disable actions, and show `"Inactive · only the current result can be acted on."` **200% font / Small (<360dp):** `Accept` and `Cancel` stack vertically automatically (`FlowRow` or `Column`) rather than squeezing side-by-side. |
| **`MetisComposer`** | Pill container (`surface2` `#2A1A25`, `28.dp` radius, `1.5.dp` `outline` border, `52.dp` min height). **Left:** `+` circular `48.dp` icon button (opens local **Quick Actions Sheet**: starter prompts, Add Memory, Timetable Import shortcut). **Center:** borderless input (`testTag("composer_input")`, local `MutableState<String>`, `maxLines = 5`, `"Ask METIS…"`). **Right:** `Mic` `48.dp` icon button (`testTag("voice_button")`) + `48.dp` circular `Send` / `Stop` lime button (`testTag("send_request")`). Voice status strip (`Listening…`, `Cancel voice`, `Retry online`) expands cleanly above/below pill when active. | **Empty:** `Send` disabled (`surface3` muted icon); voice available. **Loading (`busy`):** Input disabled, `Send` shows `20.dp` spinner. **Error (voice/length):** `#F28B82` message banner below pill + `outline` shifts to `error`. **Long text:** Grows smoothly 1 -> 5 lines, then scrolls internally. **200% font / Small:** Buttons stay `48.dp`, text field shrinks cleanly to remaining weight (`>= 120.dp`), voice strip buttons stack full-width. **Landscape (`< 480.dp`):** On non-Chat tabs, collapses to a compact `"Ask METIS"` pill in top bar or `48.dp` slim bar to preserve list height. |
| **`MetisBottomBar`** | `surface1` `#20131C`, `76.dp` height + navigation bar inset, `1.dp` `outlineVariant` top hairline. 4 destinations: `Chat`, `Plan`, `Tasks`, `History`. Selected destination sits in a filled rounded pill (`primaryContainer` `#363E16`, `onPrimaryContainer` `#E2EE7A`, `56x34.dp` minimum pill + `48.dp` total touch height). Hidden automatically when IME is visible (`WindowInsets.isImeVisible`) or width `>= 840.dp`. | **Loading:** Tab switching remains unlocked unless `request.accepting` requires visual wait (existing `MetisAppShell` keeps workspace tabs switchable). **Long text / 200% font:** `maxLines = 1` with `softWrap = false` and `TooltipBox`/contentDescription on narrow `320.dp` screens, or compact icon-emphasis at `>= 1.75x` font scale so tabs never collide. **Landscape:** Moves into collapsible left sidebar at `>= 840.dp` or compact `56.dp` bar on phone landscape. |
| **`MetisSettingsRow` & `MetisProfileCard`** | **Profile Card:** `surface2` `#2A1A25`, `20.dp` radius, `48.dp` circular mascot avatar + display name + `zoneId · locale` + `"On-device only"` pill. **Grouped Rows:** Consecutive settings grouped inside `surface2` `16.dp`-radius containers separated by `1.dp` `outlineVariant` inset hairlines. Row (`minHeight = 56.dp`): `24.dp` leading icon (`metisSecondary`), label + optional value/subtitle, trailing chevron / `Switch` / status chip. **Destructive Row:** Isolated rounded `surface2` container with `errorContainer` (`#5C1B19`) icon badge + warm-red (`#F28B82`) icon & label. | **Empty (no profile saved):** Profile card falls back cleanly to `"Local Profile · On this device"`. **Loading / Error:** Profile card renders inline shimmer/spinner or `ErrorState` with retry without hiding settings groups below. **Long text / 200% font:** Trailing summary wraps under title (`Column` fallback) and `Switch` stays aligned top-end (`48.dp` target). **Small/Landscape:** Max width `760.dp` centered in wide viewports. |
| **`MetisEmptyState`** | **Empty Chat:** Vertically centered inside `ChatWorkspace` `LazyColumn`: `88.dp` PR #44 mascot inside `#2A1A25` soft radial plum badge, single-line greeting (`InstrumentSerif` `32.sp`), compact `"Temporary chat · On-device"` pill, and 2 rounded starter pills (`"Plan my day"`, `"What should I do?"`). **Workspace Empty States:** Centered `surface2` card with subtle icon badge, `titleLarge`, `bodyMedium` helper text, and optional `SecondaryButton` recovery CTA. | **Empty / Long text / 200% font:** `LazyColumn` scroll ensures centered greeting never overlaps top bar or pill composer on `320x568.dp`, `200%` font scale, or phone landscape! |

---

## 5. Wireframes

Schematic SVG wireframes are stored in [`docs/design/wireframes/`](wireframes/):
- [Chat Empty & Active Proposal/Receipt/Undo](wireframes/01-chat-empty-and-active.svg)
- [Left Drawer & Plan Tab](wireframes/02-drawer-and-plan.svg)
- [Tasks, History & Settings](wireframes/03-tasks-history-and-settings.svg)
- [Wide / Tablet Shell (>= 840dp)](wireframes/04-wide-tablet-shell.svg)

### 5.1 Screen Text Wireframes

```text
+----------------------------------+    +----------------------------------+
| ( =) METIS           [Shield][+] |    | ( =) METIS           [Shield][+] |
|                                  |    |                                  |
|                                  |    |            +------------------+  |
|             ( Mascot )           |    |            | Remind me at 8   |  |
|                                  |    |            +------------------+  |
|           Good evening.          |    | (M) METIS                        |
|     [ Temporary chat · Local ]   |    | +------------------------------+ |
|                                  |    | | Schedule reminder  [R1 Local]| |
|     (  Plan my day         -> )  |    | | Today 20:00 · Approximate    | |
|     (  What should I do?   -> )  |    | | [ Accept proposal (Lime) ]   | |
|                                  |    | | [ Cancel ]                   | |
|                                  |    | +------------------------------+ |
|                                  |    | | Completed · Verified  [Undo] | |
| (+ )  Ask METIS...   (Mic) (Go)  |    +----------------------------------+
+----------------------------------+    | (+ )  Ask METIS...   (Mic) (Go)  |
| [Chat]   Plan    Tasks   History |    +----------------------------------+
+----------------------------------+    | [Chat]   Plan    Tasks   History |
                                        +----------------------------------+
        (A) Empty Chat                       (B) Active Chat + Proposal/Undo

+-------------------------+             +----------------------------------+
| (M) METIS               |             | (<-) Settings                    |
|     On-device · Private |             | +------------------------------+ |
| +---------------------+ |             | | (M) Local Profile            | |
| | Current temp chat   | |             | |     Asia/Kolkata · en-IN     | |
| | In-memory · 2 turns | |             | +------------------------------+ |
| +---------------------+ |             | PREFERENCES & SCHEDULE           |
| PINNED & DUE TASKS      |             | +------------------------------+ |
| * Submit DSP lab report |             | | Planning preferences       > | |
| o Review RF notes       |             | |------------------------------| |
| KNOWLEDGE & CONTEXT     |             | | Timetable JSON   Import/Undo | |
| - Memory                |             | |------------------------------| |
| - People                |             | | Proactive updates        [O] | |
| - Projects & Goals      |             | +------------------------------+ |
| - Privacy & Access      |             | VOICE, BACKUP & PRIVACY          |
|-------------------------|             | +------------------------------| |
| (Gear)     [+ New chat] |             | | Speech input             [O] | |
+-------------------------+             | | Discipline backup          > | |
                                        | | Privacy & access           > | |
                                        | +------------------------------+ |
                                        | +------------------------------+ |
                                        | | [!] Delete expired records   | | <- Warm Red
                                        | +------------------------------+ |
                                        +----------------------------------+
        (C) Left Drawer                             (D) Settings
```

---

## 6. Cross-Phase Constraints (Mandatory for PRs 1–6)

1. **UI-Only Boundary:** Zero domain behavior, Room schema, storage encryption, NLU/ML rules, or `AndroidManifest.xml` permission changes. Existing ViewModels (`ShellViewModel`, `RequestViewModel`, `RecordsViewModel`, and workspace ViewModels) retain their contracts and state invariants.
2. **Performance Non-Regression & Measurement:**
   - Keep `MetisComposer` draft in local `MutableState<String>` (preserving PR #45 `6943573` — sync to `ShellViewModel` only on submit, `ON_PAUSE`, or external shortcut replacement) so typing never triggers whole-shell recomposition.
   - Replace remaining `Column + verticalScroll` workspace bodies (`WorkspacePage`, `MemoryWorkspace`, `TodayWorkspace`, `ActivityWorkspace`) with `LazyColumn` using stable `key`s.
   - Compare before/after each PR on device/emulator using `adb shell dumpsys gfxinfo dev.metis.agent.capabilitytest framestats` (reset before typing 40 chars and scrolling 50 items), benchmarking against `origin/main` (PR #45 local draft) and `fix/nlu-off-main` (off-main NLU offload). Fail PR merge if p95 frame time or janky frame % regresses.
3. **Accessibility:** Minimum `48.dp` touch targets on all interactive controls, explicit TalkBack `contentDescription`/`stateDescription`/`heading()`/`liveRegion`, WCAG AA contrast (`>= 4.5:1` text, `>= 3.0:1` icons and interactive borders) enforced in unit tests, and verified legibility up to `200%` font scale.
4. **Screenshot Tests:** Capture automated Compose screenshots via `compose.onRoot().captureToImage()` (repo `capabilityTest` instrumentation pattern) at **`1.0x`** and **`1.5x`** font scale for key screens in each PR, alongside existing **`2.0x`** large-font instrumentation checks.

---

## 7. Phased Implementation Plan (6 Small PRs)

| PR | Scope | Target Files | Tests & Perf Gates | Screenshots (`1.0x` & `1.5x`) | Rollback Strategy |
|---|---|---|---|---|---|
| **PR 1: Theme, Tokens & Bundled OFL Fonts** | Add bundled `Plus Jakarta Sans` + `Instrument Serif` OFL TTFs; implement `MetisColorScheme`, `MetisTypography`, `MetisShapes`, `MaterialTheme` extensions, dark plum XML window themes, and PR #44 mascot composable (`MetisMascot`); default `AgentTheme` to dark plum-lime. | `res/font/*.ttf`, `res/values/themes.xml`, `res/values-night/themes.xml`, `res/values/colors.xml`, `designsystem/MetisColorScheme.kt`, `MetisTypography.kt`, `MetisShapes.kt`, `AgentTheme.kt`, `MetisComponents.kt`, `MetisIcons.kt`, `DesignSystemPreviews.kt`. | `DesignContrastTest`, `WelcomeContrastTest`, `LauncherIconManifestTest`, full `./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt`; log exact release APK delta (`assembleRelease`) and cold-start `gfxinfo`. | `DesignSystemPreview` (`1.0x`, `1.5x`), `WelcomeScreen` (`1.0x`, `1.5x`). | Revert PR 1 commit; `AgentTheme` signature stays source-compatible so downstream screens need zero changes. |
| **PR 2: Navigation Shell (4-Tab Bar + Drawer + Top Bar)** | Introduce `MetisTopBar` (drawer left, 1–2 round buttons right), `MetisBottomBar` (4 tabs: `Chat`, `Plan`, `Tasks`, `History` with filled pill), redesigned `MetisDrawer` (session card, pinned tasks, Memory/People/Projects/Privacy links, bottom-left Settings gear, bottom-right New Chat pill), `>= 840.dp` sidebar update, and `Workspace` routing bridge. | `navigation/MetisAppShell.kt`, `ShellDestination.kt`, `ShellViewModel.kt`, `Workspace.kt`, `designsystem/MetisTopBar.kt`, `MetisBottomBar.kt`, `MetisDrawer.kt`. | Update & pass `NavigationShellTest`, `FrontendResponsiveTest` (839/840dp), `LargeFontNavigationTest` (2.0x); run `gfxinfo` tab-switch & drawer animation baseline. | Empty shell `1.0x` & `1.5x`, Drawer open `1.0x` & `1.5x`, Wide `840.dp` tablet `1.0x`. | Revert PR 2 commit; `ShellUiState` & `Workspace` enum values remain backward-compatible. |
| **PR 3: Chat Screen & Pill Composer** | Build empty chat state (centered PR #44 mascot, Instrument Serif greeting, `"Temporary chat"` pill, 2 starter chips), pill `AgentComposer` (`+` local quick-actions sheet, local-state draft, mic, circular lime send/stop), redesigned `MetisMessageBubble`, and high-contrast `ActionProposal` / `ActionReceipt` / `Undo` cards. | `navigation/ChatWorkspace.kt`, `MetisComposer.kt`, `TaskRequestActions.kt`, `designsystem/AgentComposer.kt`, `ActionComponents.kt`. | `ComposerDraftProcessDeathTest`, `ChatAcceptanceSafetyTest`, `RequestFlowTest`, `VoiceInputScreenTest`, `ActionContactPermissionScreenTest`; `gfxinfo` 40-char typing & 30-turn scroll vs PR #45 baseline. | Empty Chat (`1.0x`, `1.5x`), Active Chat w/ Proposal + Receipt + Undo (`1.0x`, `1.5x`), Voice listening state (`1.0x`). | Revert PR 3 commit; `AgentApp` & `RequestViewModel` unchanged. |
| **PR 4: Settings & Privacy** | Redesign `SettingsWorkspace` with `MetisProfileCard`, grouped rounded `MetisSettingsRow` cards (Preferences, Timetable Import/Undo, Speech Input, Proactive Updates, Encrypted Backup, Privacy & Access, Debug tools), and warm-red destructive rows; refresh `Privacy` screen & dialogs. | `navigation/WorkspacePage.kt` (Settings split into `SettingsWorkspace.kt`), `PreferenceRecords.kt`, `VoiceSettingsWorkspace.kt`, `ProactiveWorkspace.kt`, `DisciplineBackupWorkspace.kt`, `TimetableWorkspace.kt`, `designsystem/MetisSettingsComponents.kt`. | `PreferenceScreenTest`, `ProactiveScreenTest`, `DisciplineBackupWorkspaceTest`, `TimetableDeviceTest`, `DebugStorageInspectionTest`; `gfxinfo` Settings scroll check. | Settings top & profile (`1.0x`, `1.5x`), Settings backup/destructive group (`1.0x`, `1.5x`). | Revert PR 4 commit; backup & timetable ViewModels/SAF contracts untouched. |
| **PR 5: Plan, Tasks, History, Memory & People** | Implement segmented `Plan` (`Calendar`/`Timetable`/`Planner`), `Tasks` (`Today`/`All`/`Habits`/`Projects`), and `History` (`Actions` w/ Undo / `Productivity` heatmap+trends+reflection) using `LazyColumn` + redesigned `TaskRow` / `ScheduleBlock` / `MemoryRow` / `TimelineRow`; restyle `Memory` & `People` drawer views. | `navigation/WorkspacePage.kt`, `CalendarWorkspace.kt`, `SavedRecords.kt`, `HabitWorkspace.kt`, `HabitContributionWorkspace.kt`, `TrendsWorkspace.kt`, `BehavioralReflectionWorkspace.kt`, `EventTimeline.kt`, `TaskActionHistory.kt`, `ReminderWorkspace.kt`, `DecisionHistory.kt`, `MemoryWorkspace.kt`, `ContactLookupPanel.kt`, `designsystem/AgentRows.kt`. | `CalendarOverlapScreenTest`, `CalendarV13ScreenTest`, `HabitCheckinScreenTest`, `HabitContributionScreenTest`, `TrendsScreenTest`, `BehavioralReflectionScreenTest`, `TaskActionScreenTest`, `ReminderScreenTest`, `DecisionScreenTest`, `MemoryEditorScreenTest`, `MemorySearchScreenTest`, `ContactSemanticsPrivacyTest`; `gfxinfo` long-list scroll check. | Plan (`1.0x`, `1.5x`), Tasks (`1.0x`, `1.5x`), History Actions & Productivity (`1.0x`, `1.5x`). | Revert PR 5 commit (or revert individual tab file since each tab view is modular). |
| **PR 6: Polish, Screenshot Matrix & Final Perf Audit** | Fine-tune spacing, `320.dp` small-screen wrapping, landscape `< 480.dp` height composer/bar behavior, TalkBack traversal polish, and consolidate new `1.0x`/`1.5x` screenshot suite into `tools/capability_testing/harness.py`. | `designsystem/*`, `navigation/*`, `app/src/androidTest/java/dev/metis/agent/*ScreenshotTest.kt`, `tools/capability_testing/harness.py`. | Full JVM unit suite, full `capabilityTest` instrumentation suite, `lintDebug`, `lintRelease`, `detekt`, final `gfxinfo` comparison report against `origin/main` & `fix/nlu-off-main`. | Full regression PNG matrix across all key screens at `1.0x` and `1.5x` (+ existing `2.0x`). | Revert PR 6 commit; prior PRs 1–5 remain independently shippable. |
