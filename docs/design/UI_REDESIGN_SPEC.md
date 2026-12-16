# METIS UI Redesign — Phase 0 Audit & Design Specification

- **Status:** Phase 0 Approved Scope (Docs Only — updated per review feedback)
- **Baseline:** `origin/main` (`6f99f2f`, including PR #44 branding assets & PR #45 local composer draft)
- **Scope:** UI-only dark-first redesign for mobile phone Jetpack Compose (`minSdk = 26`, `targetSdk = 36`). Tablet/wide layout redesign is explicitly **out of scope** for now. No behavior, data, schema, or permission changes.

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
| First-Run Welcome | `app/src/main/java/dev/metis/agent/presentation/navigation/WelcomeScreen.kt` | `welcome_screen`, `R.drawable.metis_welcome_landscape`, translucent cards, `MetisOrb(88.dp)`, `"Get started"` (`welcome_start`). | Updated automatically by PR 1 theme/typography tokens while keeping `welcome_screen` / `welcome_start` tags and `WelcomeContrastTest`. |

### 1.2 Navigation Shell & Paths

- **`MetisAppShell` (`MetisAppShell.kt`):**
  - Width `< 840.dp`: `ModalNavigationDrawer` (`280.dp`, `testTag("navigation_drawer")`).
  - Width `>= 840.dp`: collapsible `PermanentDrawerSheet` (`280.dp`, `testTag("navigation_sidebar")`) — existing `FrontendResponsiveTest` tests this boundary; tablet/wide layout redesign is out of scope for now so existing `>= 840.dp` behavior remains untouched.
  - `MetisTopBar`: hamburger button (`testTag("open_navigation")`), title + subtitle (`testTag("screen_title")`), and `MoreVert` overflow menu (`"New chat"`).
  - `MetisNavigation`: 10-item flat `Column` (`"M E T I S"`, `"New chat"` `PrimaryButton` with `testTag("new_chat")`, and `Workspace.entries` `NavigationDrawerItem`s tagged `workspace_<NAME>`).
  - Persistent bottom `MetisComposer` (`800.dp` max width) visible across **all 10 workspaces** and the `privacyOpen` overlay.
  - Confirmation `AlertDialog` for `"New chat"` (`testTag("confirm_new_chat")`) when turns or draft exist; blocked while `request.accepting`.
- **`ShellViewModel` & `ShellUiState` (`ShellViewModel.kt`, `ShellDestination.kt`):**
  - Legacy `ShellDestination` enum (`TODAY`, `PLAN`, `AGENT`, `TIMELINE`, `YOU`) is retained for `SavedStateHandle` persistence and mapped 10-to-5 in `Workspace.destination()`, plus referenced by `FoundationRecords`.
  - `composerOpen` (`openComposer()` / `closeComposer()`) in `ShellUiState` is unused in `MetisAppShell`, though kept for `ShellStateTest` / `handlesBack`.
  - **Back Priority (`BackHandler` -> `ShellViewModel.goBack()`):** Close modal drawer -> dismiss `composerOpen` -> close `privacyOpen` -> clear `selectedEntity` -> return to `Workspace.CHAT` -> system back.
  - **Cross-workspace Submit:** Submitting from any workspace records `ConversationOrigin(workspace, selectedEntity)`, clears draft, and switches to `Workspace.CHAT`.

### 1.3 Inventory of Current Screens, Overlays & Dialogs

| Route / Surface | File(s) | Current UI Structure | Dialogs / Overlays / Sub-views | Reusability |
|---|---|---|---|---|
| `Workspace.CHAT` ("METIS") | `ChatWorkspace.kt`, `TaskRequestActions.kt` | `LazyColumn(testTag("chat_messages"))`; `ChatGreeting` (`MetisOrb(96.dp)`, time-of-day text, 2 starter `OutlinedButton`s); user `primaryContainer` bubble; agent text + `TaskRequestActions` (10 proposal cards + `"Undo accepted action"`) + inline choice/contact permission buttons + `"Action receipt"` `MetisCard`s; `"New message ↓"` button. | `VoicePurpose` `AlertDialog` (in `MetisComposer.kt`). | **High:** `LazyColumn` scroll/new-message logic, `TaskRequestActions`, `ProposalDisplay` wiring, inactive-turn guards, and all `testTag`s. |
| `Workspace.TODAY` ("Today") | `WorkspacePage.kt` (`TodayWorkspace`), `SavedRecords.kt`, `FoundationRecords.kt`, `PlanningRecords.kt` | `Column + verticalScroll`; date header; open task count card; `"Up next"` `ScheduleBlock`; `"Due today & overdue"` / `"All tasks"` toggle (`all_tasks_filter`); task cards with inline `"Task details"`; link card to `Plan`; focus sessions list. | Inline entity expansion (`selectedEntity`). | **High logic, Low layout:** Reuse `RecordsUiState` filtering & `all_tasks_filter` semantics; replace outer `verticalScroll` `Column` with `LazyColumn`. |
| `Workspace.HABITS` ("Habits") | `HabitWorkspace.kt`, `HabitContributionWorkspace.kt` | 7-day `FilterChip` row + manual `yyyy-MM-dd` backfill; expected habit `Checkbox` rows; mood 1–5 chips + note + `"Save check-in"`; `"New habit"` form; active/archived `HabitCard`s; 53-week `Canvas` heatmap + streaks + rules toggle + legend + selected-day card. | Delete habit `AlertDialog` (`habit_confirm_delete`). | Existing route retained in code; not promoted to the primary 4-tab layout until explicitly shipped. |
| `Workspace.PLAN` ("Plan") | `WorkspacePage.kt`, `CalendarWorkspace.kt`, `SavedRecords.kt`, `FoundationRecords.kt` | Month grid (`Previous`/`Next`, 7-col `TextButton`s `calendar_day_<date>`); `"Add event"`; day events `ScheduleBlock` + overlap errors + Edit/Delete; `"Plan my day/evening"` buttons; all schedule blocks + `"Review reminder for this block"`; inactive reminders/routines; `"All tasks"` list. | Add/Edit event `AlertDialog`; Delete event `AlertDialog`; `CalendarConflictDialog` (with `LocalDensity` override). | **High:** `CalendarEditorViewModel`, `CalendarWorkspace` overlap/conflict dialogs, `ScheduleRecords`, all `testTag`s. |
| `Workspace.MEMORY` ("Memory") | `MemoryWorkspace.kt`, `MemoryOriginFilter.kt`, `MemoryEditDialogs.kt` | `"Add memory"`, `"Review expired memories"`, search `OutlinedTextField`, origin filter `DropdownMenu`, `MetisCard` list with ranking scores, metadata, expiry, edit/delete buttons. | Add/Edit `AlertDialog` (with Type/Retention/Importance menus); Delete / Expired batch delete `AlertDialog`. | **High:** `MemoryEditorViewModel`, search/filter state, privacy notices, dialogs; convert list to `LazyColumn`. |
| `Workspace.PEOPLE` ("People") | `WorkspacePage.kt`, `ContactLookupPanel.kt` | `ContactLookupPanel` (`contact_query`, `find_contact`, `READ_CONTACTS` rationale/permission/ambiguity/resolved transient UI) + saved encrypted `SavedPerson` cards with inline `"View saved details"`. | Inline `ContactLookupUiState` card states. | **High:** Privacy-redacted semantics in `ContactLookupPanel` (`editableText = "•••"`, `toString()` redaction) must stay untouched. |
| `Workspace.PROJECTS_GOALS` | `WorkspacePage.kt`, `PlanningRecords.kt` | `EmptyState` or `MetisCard` per `SavedProject` / `SavedGoal` with status and linked task titles. | None. | Existing route retained in code; not promoted into `Tasks` until explicitly shipped. |
| `Workspace.INSIGHTS` | `WorkspacePage.kt`, `TrendsWorkspace.kt`, `BehavioralReflectionWorkspace.kt` | Window chips (`30/60/90 days`), `LinearProgressIndicator` bars, weekday stats, associations, 30d evolution, `"Gentle observations"` switch & dismissible cards; Behavioral Reflection consent switch, Today/Week triggers, saved summaries. | Delete saved reflections `AlertDialog`. | Existing route retained in code; not promoted into `History` until explicitly shipped. |
| `Workspace.ACTIVITY` | `WorkspacePage.kt`, `EventTimeline.kt`, `TaskActionHistory.kt`, `ReminderWorkspace.kt`, `DecisionHistory.kt` | 4 vertical `FilterChip`s (`Timeline`, `Task actions`, `Reminders`, `Decisions`) inside one `MetisCard` switching 4 sub-views with expandable audit/explanation rows & retry/cancel/undo buttons. | None. | **Medium-High:** ViewModels & data models are reusable; sub-view rows need proper cards, horizontal scrollable filter chips, and `LazyColumn`. |
| `Workspace.SETTINGS` | `WorkspacePage.kt`, `PreferenceRecords.kt`, `VoiceSettingsWorkspace.kt`, `ProactiveWorkspace.kt`, `DisciplineBackupWorkspace.kt`, `TimetableWorkspace.kt`, `StorageDeveloperTools.kt` | `ProfileCard`, `PreferenceRecords`, `VoiceSettingsWorkspace`, `ProactiveWorkspace`, `DisciplineBackupWorkspace`, `TimetableWorkspace`, `"Privacy & data"` card (`open_privacy` -> `privacyOpen` full-page view), debug `StorageDeveloperTools` (no-op in release). | 3 backup `AlertDialog`s (`ExportPasswordDialog`, `ImportPasswordDialog`, `ImportPreviewDialog`); Timetable validation/confirm `AlertDialog`; SAF pickers. | **Medium:** Add in-app `"Open-source licenses"` entry in PR 1; later restructure Settings into Profile Card + grouped rounded rows. |

### 1.4 Current Theme & Design-System Component Audit

- **Theme (`AgentTheme.kt`, `MetisComponents.kt`):**
  - Cold-blue Material 3 palettes (`AgentLightColors`: `#285BDA` / `#F7F9FE`; `AgentDarkColors`: `#AAC7FF` / `#091321`), disconnected from PR #44 branding (`#2A1A25` Dark Plum, `#A5B717` Mascot Lime in `docs/branding.md` and `res/values/ic_launcher_colors.xml`).
  - `MetisTokens.colors` hardcodes semantic `success`/`warning`/`orbCore`/`orbGlow` outside `CompositionLocal`.
  - `AgentTypography` uses system `FontFamily.SansSerif` with fixed `lineHeight = size + 8` and lacks `titleMedium`/`titleSmall`/`labelMedium`/`labelSmall` customization.
  - `AgentShapes` defines `16/18/20/24.dp`. `AgentSpacing` defines `4/8/12/16/20/24/32/40/48.dp`.
- **Shared Components (`presentation/designsystem/`):**
  - **Keep & Restyle:** `PrimaryButton`, `SecondaryButton`, `AgentIconButton`, `AgentComposer` (+ `ComposerState`), `ActionProposal` (+ `ProposalDisplay`), `ActionReceipt` (+ `ReceiptDisplay`), `ConfirmationSheet` (unused in production routes; keep available), `TaskRow`, `ScheduleBlock`, `MemoryRow`, `TimelineRow`, `EmptyState`, `LoadingState`, `ErrorState`, `PermissionExplainer`, `MetisCard`, `MetisSectionHeader`.
  - **Replace / Upgrade:** `MetisOrb` (replace abstract arcs on greeting/profile with official PR #44 mascot asset in PR 3 while keeping lightweight animated pulse for busy/listening states), `MetisIcons` (expand beyond 3 icons with consistent rounded vector icons), and `WorkspacePage`'s monolithic `verticalScroll` `Column` (migrate to per-screen `LazyColumn` with stable keys).

---

## 2. Information Architecture (IA)

### 2.1 Evaluation of Proposed Layout vs. METIS Constraints

1. **Temporary Chat vs. "Recent Conversations":** Per `UI_CONTRACT.md` and `R.string.draft_privacy`, METIS conversations are **strictly temporary and in-memory only** — submitted requests and responses are never persisted to Room or `SavedStateHandle`. Under the **UI-only constraint** (no data/schema changes), the drawer shows an honest **Current Session** item (`"Temporary chat · N turns"` or `"New session"`), never fabricated persisted history.
2. **Only Shipped Sections — No Empty Placeholders:**
   - **`Tasks`** tab shows **ONLY `Today` and `All`** (today's due/overdue tasks + Up next + all saved tasks).
   - **`History`** tab shows **ONLY `Actions`** (`Timeline`, `Task actions` with Undo, `Reminders`, `Decisions`).
   - `Habits`, `Projects`, and `Productivity` are **not** added as tabs, segments, or empty placeholders until those dedicated feature phases are explicitly shipped in the redesigned UI.
3. **Drawer Access for Existing Knowledge Workspaces:** `Memory`, `People`, and `Privacy & Access` live under a compact **"Knowledge & Context"** group in the Drawer so existing saved-data capabilities stay reachable without exceeding 4 bottom tabs.
4. **Global Composer & `ConversationOrigin` Compatibility:** Existing `NavigationShellTest` asserts `composer_input` is present on every top-level destination and `AgentApp` captures `ConversationOrigin(workspace, selectedEntity)` when submitting from non-chat tabs. Keeping a compact single-line pill composer docked above the 4-tab bar across top-level tabs (auto-hiding the tab bar while the IME is open) satisfies both chat-first flow and existing test contracts.

### 2.2 Recommended Final Information Architecture (Phone Scope)

| Surface | Destination / Section | Mapped METIS Features & ViewModels |
|---|---|---|
| **Tab 1: `Chat`** *(Default)* | `Workspace.CHAT` | `ChatWorkspace`: centered mascot empty state, greeting, 2 starter chips, `LazyColumn` turns, inline `ActionProposal` cards, `ActionReceipt` cards, prominent inline `Undo`, clarification & contact-choice buttons, `MetisComposer` (pill composer + `+` local quick-actions sheet + voice). |
| **Tab 2: `Plan`** | `Workspace.PLAN` | Segmented sub-views: **`Calendar`** (`CalendarWorkspace` month grid, add/edit/delete events, conflict warnings) · **`Timetable`** (active imported `TimetableRepository` weekly blocks & routine rules preview + link to Settings SAF import) · **`Planner`** (`ScheduleRecords` `"Plan my day"` / `"Plan my evening"`, accepted blocks with `"Review reminder"`, `FoundationRecords(PLAN)` reminders/routines). |
| **Tab 3: `Tasks`** | `Workspace.TODAY` | Segmented sub-views: **`Today`** (`TodayWorkspace` due today & overdue, `"Up next"` block, open count) · **`All`** (`TaskRecords` all saved tasks + `"Task details"` + prerequisites). |
| **Tab 4: `History`** | `Workspace.ACTIVITY` | **`Actions`** view (`ActivityWorkspace`): horizontal filter pills for `Timeline` (`EventTimeline` w/ audit trails), `Task actions` (`TaskActionHistory` w/ prominent **Undo**), `Reminders` (`ReminderWorkspace` w/ retry/cancel), and `Decisions` (`DecisionHistory`). |
| **Left Drawer** (`MetisDrawer`) | Brand header + Sections + Footer | **Header:** PR #44 mascot + `METIS` + `"On-device · Private"` badge.<br>**Session:** `Current temporary chat` (`N turns · Not saved to disk`).<br>**Pinned & Active Tasks:** Top 3–5 open/due-today tasks from `RecordsUiState.tasks`.<br>**Knowledge & Context:** `Memory` (`MemoryWorkspace`), `People` (`PeopleWorkspace` + `Find contact`), `Privacy & Access` (`privacyOpen`).<br>**Footer:** Settings gear button (**bottom-left**, `48.dp`) + `+ New chat` lime pill (**bottom-right**, `48.dp`). |
| **Secondary Full Screens** *(Push from Drawer, hides Bottom Tab Bar)* | `Memory`, `People`, `Settings`, `Privacy & Access` | Top bar swaps drawer icon for **Back (`<-`)** (`handlesBack` / `goBack()`). `Settings` renders `ProfileCard`, grouped rounded rows for Preferences, Timetable Import/Undo, Speech Input, Proactive Updates, Encrypted Discipline Backup, Privacy & Access, Open-Source Licenses, Debug Tools, and warm-red destructive rows for existing deletion flows (e.g., expired memories). |

### 2.3 Proposal, Accept, Receipt & Undo Prominence Rules

- **Proposals:** Active proposals render inside a dedicated high-contrast `surface2` (`#2A1A25`) card with a `4.dp` left Mascot Lime (`#A5B717`) accent strip, `1.5.dp` `outline`/`primary` border, explicit Risk badge (`R1 · Local`, `R2 · External`, `R3 · Permanent`), expiry timer, and full-height (`>= 48.dp`) primary lime **`Accept proposal`** + outlined **`Cancel`** buttons.
- **Receipts & Undo:** Executed turns show an immediate semantic status badge (`Completed · Verified` in `successContainer`, `Opened another app` in `warningContainer`, `Failed` in `errorContainer`). Whenever `receipt.outcome.undo == LOCAL_REVISION_CHECKED` (or in `History -> Actions` and `Timetable` undo), an explicit outlined pill **`Undo`** button (`>= 48.dp` target) sits directly inside the receipt card.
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
| `metisTertiary` | `tertiary` | `#E2B4CA` | Orchid accent for charts/secondary distinction | `onTertiary` (`#2E1422`) `9.37:1` |
| `metisTertiaryContainer` | `tertiaryContainer` | `#4E2A3D` | Secondary tonal highlight | `onTertiaryContainer` (`#FCD9EA`) `9.44:1` |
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

Dark mode ships first (`AgentTheme(darkTheme = true)` default during Phases 1–6; `AgentLightColors` stays populated with contrast-verified light plum-olive tokens for test parity when explicitly passed `darkTheme = false`). Light Mode pairs warm plum-tinted white (`#FCF7FA` bg, `#FFFFFF` surface1, `#F5ECF2` surface2, `#EDE0E9` surface3, `#23131E` text at `16.75:1`, `#5F4957` secondary text at `7.69:1`, `#7F6876` outline at `4.78:1`, `#B3261E` error at `6.17:1`) with an accessible darkened olive-lime `primary = #586400` (`6.49:1` on `#FFFFFF`, `5.61:1` on `#F5ECF2`, `onPrimary = #FFFFFF` `6.49:1`).

### 3.2 Bundled Open-Licensed Typography, License Texts & APK Impact

- **Constraint Check:** `AndroidManifest.xml` declares zero `INTERNET` permission. Downloadable fonts are strictly prohibited. All font files and full SIL OFL 1.1 license texts are bundled offline (`app/src/main/res/font/` and `app/src/main/res/raw/`), accompanied by an **in-app licenses dialog** accessible from Settings (`"Open-source licenses"`).
- **Selected Typefaces (SIL Open Font License 1.1):**
  1. **UI Sans — Plus Jakarta Sans** (`SIL OFL 1.1`): 3 static weights (`plus_jakarta_sans_regular.ttf`, `plus_jakarta_sans_medium.ttf`, `plus_jakarta_sans_semibold.ttf`, ~95 KB each).
  2. **Greeting Serif (Display Accent) — Instrument Serif** (`SIL OFL 1.1`): `instrument_serif_regular.ttf` (~45 KB) for `metisText.greetingDisplay`. Never use serif for dense lists or proposals.
- **APK Size Impact:** Measured before vs. after `assembleRelease` APK delta recorded directly in PR 1 (~330 KB raw assets + ~10 KB OFL license texts).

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
| `labelSmall` | `PlusJakartaSans` | `11.sp` | `16.sp` | `Medium` (500) | `0.4.sp` | Calendar weekday header |

### 3.3 Spacing, Radii, Elevation & Motion Tokens

| Category | Token | Value | Usage |
|---|---|---|---|
| **Spacing (`MetisSpacing`)** | `micro` / `tiny` / `small` / `medium` | `2.dp` / `4.dp` / `8.dp` / `12.dp` | Hairline offsets, badge gaps, row inner spacing, stack gaps |
| | `screen` / `roomy` / `large` / `xl` | `16.dp` / `20.dp` / `24.dp` / `32.dp` | Screen gutters, card inner padding, section breaks |
| | `touchTarget` / `composerMin` / `tabBarHeight` | `48.dp` / `52.dp` / `76.dp` | Minimum interactive target, composer pill height, bottom bar height |
| | `drawerWidth` / `maxChatWidth` / `maxWorkspaceWidth` | `300.dp` (modal) / `760.dp` / `1080.dp` | Drawer width, centered chat readability cap |
| **Radii (`MetisRadii` / `Shapes`)** | `xs` / `sm` / `md` / `lg` / `xl` / `pill` | `8.dp` / `12.dp` / `16.dp` / `20.dp` / `24.dp` / `50%` | Tags / nested chips / settings cards / bubbles & proposals / sheets / composer, buttons, active tab pill |
| **Elevation (`MetisElevation`)** | `flat` / `card` / `floating` / `modal` | `0.dp` / `0.dp` (`1.dp` hairline) / `2.dp` / `4.dp` | No heavy shadows; depth comes from `Background -> Surface 1 -> 2 -> 3` |
| **Motion (`MetisMotion`)** | `instant` / `fast` / `standard` / `emphasized` / `pulse` | `0ms` / `120ms` / `200ms` / `280ms` / `1600ms` | Reduced motion / press & pill / tab crossfade & card expand / drawer & sheet / active mascot pulse (`ANIMATOR_DURATION_SCALE` checked) |

### 3.4 Compose Theme File Layout (`MaterialTheme` Extensions)

- `MetisColorScheme.kt`: `MetisColors` `@Immutable` data class (`success`, `onSuccess`, `successContainer`, `onSuccessContainer`, `warning`, `onWarning`, `warningContainer`, `onWarningContainer`, `surface1`, `surface2`, `surface3`, `orbCore`, `orbGlow`), `MetisDarkColorScheme`, `MetisLightColorScheme`, `LocalMetisColors`.
- `MetisTypography.kt`: `MetisSansFontFamily`, `MetisGreetingFontFamily`, `MetisTextExtensions`, `MetisTypography`, `LocalMetisTextExtensions`.
- `MetisShapes.kt`: `MetisShapes`, `MetisSpacing`, `MetisRadii`, `MetisElevation`, `MetisMotion`, `LocalMetisSpacing`, `LocalMetisRadii`, `LocalMetisMotion`.
- `AgentTheme.kt`: Retains `AgentDarkColors` / `AgentLightColors` / `AgentSpacing` / `AgentTheme(darkTheme: Boolean = true)` public API and exposes `MaterialTheme.metisColors`, `MaterialTheme.metisSpacing`, `MaterialTheme.metisRadii`, `MaterialTheme.metisMotion`, `MaterialTheme.metisText`.

---

## 4. Component Specification & Cross-Cutting States

| Component | Structure & Visual Rules | Empty / Loading / Error / Long Text / 200% Font / Small / Landscape States |
|---|---|---|
| **`MetisTopBar`** | `64.dp` min height, `background` `#160D13`. Left: `48.dp` circular `surface2` button (Drawer on root tabs, Back `<-` on Drawer-pushed routes). Center-left: `titleLarge` (`screen_title`). Right: 1–2 round `48.dp` `surface2` buttons (e.g., Privacy Shield + New Chat `+`). | **Loading:** New Chat disabled while `request.accepting`. **Long text:** Single-line ellipsized title. **200% font:** `defaultMinSize(minHeight = 64.dp)` grows vertically without clipping. **Small/Landscape:** Drops subtitle on `< 360.dp` width or `< 480.dp` height. |
| **`MetisDrawer` & `MetisDrawerItem`** | `300.dp` `ModalDrawerSheet`, `surface1` `#20131C`, rounded end `24.dp`. Header: PR #44 mascot + `METIS` + `"On-device · Private"`. Body (`LazyColumn`): Temporary chat session card, Pinned & Due Tasks (up to 5), `Memory`, `People`, `Privacy & Access`. Footer: Settings gear bottom-left (`48.dp`) + `+ New chat` lime pill bottom-right (`48.dp`). | **Empty:** `"No open pinned tasks"` muted row. **Loading/Error:** Inline task loading/retry hint without blocking nav. **Long text / 200% font:** Wraps up to 2 lines; body scrolls while header & footer remain pinned above insets. |
| **`MetisMessageBubble`** | User: right-aligned `secondaryContainer` `#3D2736`, `20.dp` radius (`6.dp` bottom-end), optional `"From <Workspace>"` chip. Agent: left-aligned `METIS` label + `20.dp` mascot badge + selectable `bodyLarge`. | **Loading:** Adjacent active row shows pulsing `MetisOrb` + `LiveRegionMode.Polite`. **Error:** Error icon + `#F28B82` text (never color alone). **Long text / 200% font / Small / Landscape:** `SelectionContainer` wraps cleanly within `85%` max width (`760.dp` cap). |
| **`MetisProposalCard` (+ Receipt & Undo)** | Proposal: `surface2` `#2A1A25`, `20.dp` radius, `4.dp` lime left strip, `1.5.dp` `outline`/`primary` border, Risk pill, detail rows, Reason/Evidence, `48.dp` lime `Accept proposal` + outlined `Cancel`. Receipt: semantic status pill + prominent `48.dp` `Undo` button when reversible. | **Loading:** Inline spinner + `stateDescription = "Working"`. **Error/Inactive:** Unavailable `#F28B82` warning; retired cards dim borders and disable controls with `"Inactive · only the current result can be acted on."` **200% font / Small:** Buttons stack vertically rather than clipping. |
| **`MetisComposer`** | Pill (`surface2`, `28.dp` radius, `1.5.dp` `outline` border, `52.dp` min height): `+` local quick-actions button left, local-state input center (`maxLines = 5`), `Mic` + circular lime `Send`/`Stop` (`48.dp`) right; expandable voice status strip. | **Empty:** `Send` disabled. **Loading:** Input disabled, `20.dp` spinner. **Error:** `#F28B82` error banner + `error` border. **Long text:** Expands 1->5 lines then scrolls internally. **200% font / Small / Landscape:** Buttons stay `48.dp`; on landscape `< 480.dp` height on non-Chat tabs, uses slim bar height to preserve content viewport. |
| **`MetisBottomBar`** | `surface1` `#20131C`, `76.dp` height + nav bar inset, `1.dp` `outlineVariant` top hairline. 4 tabs: `Chat`, `Plan`, `Tasks`, `History`; active tab in filled `primaryContainer` `#363E16` pill (`48.dp+` target). Auto-hides when IME is open. | **Long text / 200% font / Small:** Single-line crisp labels with `contentDescription` and responsive icon-emphasis at `>= 1.75x` scale so items never wrap or collide. **Landscape:** Compact `56.dp` height. |
| **`MetisSettingsRow` & `MetisProfileCard`** | Profile Card: `surface2` `20.dp` radius, mascot avatar, display name, `zoneId · locale`, `"On-device only"` pill. Grouped `surface2` `16.dp`-radius containers with `1.dp` `outlineVariant` inset hairlines, `56.dp` min row height, trailing value/chevron/`Switch`. Destructive row: `errorContainer` icon badge + `#F28B82` warm-red text & icon. | **Empty:** Profile defaults to `"Local Profile · On this device"`. **Loading/Error:** Inline spinner or retry state without hiding rows below. **Long text / 200% font:** Trailing summary wraps under title while `Switch` stays aligned top-end (`48.dp`). |
| **`MetisEmptyState`** | Empty Chat: vertically centered `88.dp` PR #44 mascot inside soft `#2A1A25` halo, `InstrumentSerif` `32.sp` greeting, `"Temporary chat · On-device"` pill, 2 starter chips. Workspace empty states: `surface2` card with title, description, and optional retry/CTA. | **Small / 200% font / Landscape:** Lives inside scrollable `LazyColumn` so mascot + greeting + chips never collide with top bar or pill composer. |

---

## 5. Wireframes

Schematic SVG wireframes are stored in [`docs/design/wireframes/`](wireframes/):
- [Chat Empty & Active Proposal/Receipt/Undo](wireframes/01-chat-empty-and-active.svg)
- [Left Drawer & Plan Tab](wireframes/02-drawer-and-plan.svg)
- [Tasks (Today | All), History (Actions) & Settings](wireframes/03-tasks-history-and-settings.svg)

### 5.1 Screen Text Wireframes

```text
+----------------------------------+    +----------------------------------+
| ( =) METIS           [Shield][+] |    | ( =) METIS           [Shield][+] |
|                                  |    |                                  |
|             ( Mascot )           |    |            +------------------+  |
|                                  |    |            | Remind me at 8   |  |
|           Good evening.          |    |            +------------------+  |
|     [ Temporary chat · Local ]   |    | (M) METIS                        |
|                                  |    | +------------------------------+ |
|     (  Plan my day         -> )  |    | | Schedule reminder  [R1 Local]| |
|     (  What should I do?   -> )  |    | | Today 20:00 · Approximate    | |
|                                  |    | | [ Accept proposal (Lime) ]   | |
|                                  |    | | [ Cancel ]                   | |
|                                  |    | +------------------------------+ |
|                                  |    | | Completed · Verified  [Undo] | |
| (+ )  Ask METIS...   (Mic) (Go)  |    +----------------------------------+
+----------------------------------+    | (+ )  Ask METIS...   (Mic) (Go)  |
| [Chat]   Plan    Tasks   History |    +----------------------------------+
+----------------------------------+    | [Chat]   Plan    Tasks   History |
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
| o Review RF notes       |             | | Timetable JSON   Import/Undo | |
| KNOWLEDGE & CONTEXT     |             | | Proactive updates        [O] | |
| - Memory                |             | +------------------------------+ |
| - People                |             | VOICE, BACKUP & PRIVACY          |
| - Privacy & Access      |             | +------------------------------+ |
|-------------------------|             | | Speech input             [O] | |
| (Gear)     [+ New chat] |             | | Discipline backup          > | |
+-------------------------+             | | Privacy & access           > | |
                                        | | Open-source licenses     OFL | |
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
   - Replace remaining `Column + verticalScroll` workspace bodies with `LazyColumn` using stable `key`s.
   - Measure typing & scroll on an isolated emulator via `adb shell dumpsys gfxinfo dev.metis.agent.capabilitytest framestats` before and after each PR, comparing against `origin/main` (PR #45 local draft) and the send-stall perf fix once merged.
3. **Accessibility:** Minimum `48.dp` touch targets on all interactive controls, explicit TalkBack `contentDescription`/`stateDescription`/`heading()`/`liveRegion`, WCAG AA contrast (`>= 4.5:1` text, `>= 3.0:1` icons and interactive borders), and verified legibility up to `200%` font scale.
4. **Screenshot Tests:** Capture automated Compose screenshots at `1.0x` and `1.5x` font scale (alongside existing `2.0x` checks) for key screens before and after changes. Reuses existing `androidx.compose.ui:ui-test-junit4` `captureToImage()` instrumentation tests unless a dedicated screenshot library is explicitly approved and listed with version and rationale.
5. **One PR at a Time:** Each PR ships with CI status, test counts, `gfxinfo` typing & scroll numbers, and a phone verification checklist, then stops for user review and merge.

---

## 7. Phased Implementation Plan (Small, Sequential PRs)

| PR | Scope & Gate | Target Files | Tests, Perf & Screenshots (`1.0x` & `1.5x`) | Rollback Strategy |
|---|---|---|---|---|
| **PR 0: Docs Spec** | Phase 0 audit, approved IA, dark plum-lime tokens, wireframes, PR plan (`docs/ui-redesign-phase0`). | `docs/design/UI_REDESIGN_SPEC.md`, `docs/design/wireframes/*.svg`. | Docs only; `git diff --check`. | Close/revert docs PR. |
| **PR 1: Theme, Tokens, Fonts & Licenses** | Tokens, dark plum-lime `ColorScheme` + extensions, dark launch `themes.xml`, bundled `Plus Jakarta Sans` & `Instrument Serif` OFL TTFs + full OFL texts + Settings `"Open-source licenses"` dialog. **No layout changes.** | `res/font/*.ttf`, `res/raw/*_ofl.txt`, `res/values*/themes.xml`, `res/values/colors.xml`, `designsystem/MetisColorScheme.kt`, `MetisTypography.kt`, `MetisShapes.kt`, `AgentTheme.kt`, `MetisComponents.kt`, `WorkspacePage.kt` (licenses dialog trigger only). | `DesignContrastTest`, `WelcomeContrastTest`, full JVM + lint + detekt + emulator `capabilityTest`; **APK size before/after**; **zero new deps** (or explicit list); **`gfxinfo` typing/scroll**; **before/after screenshots at `1.0x` & `1.5x`**. | Revert PR 1 commit; `AgentTheme` signature stays source-compatible. |
| **PR 2: Phone Navigation Shell** | `MetisTopBar`, `MetisBottomBar` (4 tabs: `Chat | Plan | Tasks | History` with filled pill), redesigned `MetisDrawer` (temp session card, pinned tasks, Memory/People/Privacy, bottom-left Settings, bottom-right New Chat). No tablet/wide redesign. | `navigation/MetisAppShell.kt`, `ShellDestination.kt`, `ShellViewModel.kt`, `Workspace.kt`, `designsystem/MetisTopBar.kt`, `MetisBottomBar.kt`, `MetisDrawer.kt`. | `NavigationShellTest`, `FrontendResponsiveTest`, `LargeFontNavigationTest` (2.0x); `gfxinfo` tab-switch & drawer scroll; `1.0x` & `1.5x` shell/drawer screenshots. | Revert PR 2 commit; `ShellUiState` & `Workspace` remain backward-compatible. |
| **PR 3: Chat Screen & Pill Composer** *(Blocked until send-stall perf fix merges)* | Empty chat (PR #44 mascot, Instrument Serif greeting, 2 starter chips), pill `AgentComposer` (`+` quick actions, local draft, mic, circular lime send/stop), `MetisMessageBubble`, high-contrast `ActionProposal` / `ActionReceipt` / `Undo`. | `navigation/ChatWorkspace.kt`, `MetisComposer.kt`, `TaskRequestActions.kt`, `designsystem/AgentComposer.kt`, `ActionComponents.kt`. | `ComposerDraftProcessDeathTest`, `ChatAcceptanceSafetyTest`, `RequestFlowTest`, `VoiceInputScreenTest`, `ActionContactPermissionScreenTest`; `gfxinfo` typing & scroll vs send-stall fix baseline; `1.0x` & `1.5x` chat screenshots. | Revert PR 3 commit; `RequestViewModel` unchanged. |
| **PR 4: Settings & Privacy** | `MetisProfileCard`, grouped rounded `MetisSettingsRow` cards (Preferences, Timetable Import/Undo, Speech Input, Proactive Updates, Encrypted Backup, Privacy & Access, Open-Source Licenses, Debug Tools), warm-red destructive rows. | `navigation/SettingsWorkspace.kt`, `WorkspacePage.kt`, `PreferenceRecords.kt`, `VoiceSettingsWorkspace.kt`, `ProactiveWorkspace.kt`, `DisciplineBackupWorkspace.kt`, `TimetableWorkspace.kt`, `designsystem/MetisSettingsComponents.kt`. | `PreferenceScreenTest`, `ProactiveScreenTest`, `DisciplineBackupWorkspaceTest`, `TimetableDeviceTest`, `DebugStorageInspectionTest`; `gfxinfo` Settings scroll; `1.0x` & `1.5x` Settings screenshots. | Revert PR 4 commit; backup & timetable ViewModels untouched. |
| **PR 5: Plan, Tasks, History, Memory & People** | Segmented `Plan` (`Calendar`/`Timetable`/`Planner`), `Tasks` (`Today`/`All` only), `History` (`Actions` only) with `LazyColumn` + redesigned rows; restyle `Memory` & `People` drawer views. Zero empty placeholders. | `navigation/WorkspacePage.kt`, `CalendarWorkspace.kt`, `SavedRecords.kt`, `EventTimeline.kt`, `TaskActionHistory.kt`, `ReminderWorkspace.kt`, `DecisionHistory.kt`, `MemoryWorkspace.kt`, `ContactLookupPanel.kt`, `designsystem/AgentRows.kt`. | `CalendarOverlapScreenTest`, `CalendarV13ScreenTest`, `TaskActionScreenTest`, `ReminderScreenTest`, `DecisionScreenTest`, `MemoryEditorScreenTest`, `MemorySearchScreenTest`, `ContactSemanticsPrivacyTest`; `gfxinfo` scroll; `1.0x` & `1.5x` screenshots. | Revert PR 5 commit (modular per tab). |
| **PR 6: Polish & Final Audit** | Small-screen (`320.dp`) wrapping, phone landscape `< 480.dp` height tuning, TalkBack traversal polish, consolidated `1.0x`/`1.5x` screenshot verification & `gfxinfo` comparison report. | `designsystem/*`, `navigation/*`, `app/src/androidTest/java/dev/metis/agent/*ScreenshotTest.kt`, `tools/capability_testing/harness.py`. | Full JVM + `capabilityTest` instrumentation + `lintDebug` + `lintRelease` + `detekt` + final `gfxinfo` report. | Revert PR 6 commit; PRs 1–5 remain independently shippable. |
