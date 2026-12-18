# UI Redesign PR 1 — Theme, Tokens, Fonts & Open-Source Licenses

## Scope
- **Theme, tokens, typography, shapes, bundled OFL 1.1 fonts, and in-app font licenses dialog only.** No screen layout redesigns, behavior changes, Room schema changes, or new Android permissions.
- Dark plum-lime palette first (`#160D13` background canvas, `#20131C` / `#2A1A25` / `#362330` / `#422C3B` surface ladder, `#A5B717` accent, light palette prepared in `MetisLightColors` / `AgentLightColors`).

## Fonts & SIL OFL 1.1 Compliance
- Bundled static TTFs under `app/src/main/res/font/`:
  - `plus_jakarta_sans_regular.ttf` (128,972 B), `plus_jakarta_sans_medium.ttf` (129,180 B), `plus_jakarta_sans_semibold.ttf` (129,288 B)
  - `instrument_serif_regular.ttf` (70,012 B) — used for `MaterialTheme.metisText.greetingDisplay`
- License texts committed in `docs/licenses/` (`plus_jakarta_sans_OFL.txt`, `instrument_serif_OFL.txt`) and bundled offline in `app/src/main/res/raw/` (`plus_jakarta_sans_ofl.txt` 4,402 B, `instrument_serif_ofl.txt` 4,405 B).
- **In-app licenses entry:** Settings (`WorkspacePage.kt`) exposes `Open-source licenses` (`open_licenses`), opening `OpenSourceLicensesDialog` to read both full SIL OFL 1.1 texts offline.
- **Permissions:** Unchanged (zero `INTERNET` permission; verified by `FontLicenseTest`).

## New Dependencies
- **None added** (`gradle/libs.versions.toml` and `app/build.gradle.kts` dependency declarations unchanged).
- Screenshot capture (`UiRedesignScreenshotTest`) reuses existing `androidx.compose.ui:ui-test-junit4` (via `compose-bom = 2025.04.01`) with `captureToImage()`, avoiding external screenshot plugin additions while keeping PR 1 theme/token-scoped and offline.

## APK Size Before vs. After (`origin/main` `6f99f2f` -> PR 1)
| Artifact | Before (bytes) | After (bytes) | Delta |
|---|---:|---:|---:|
| `app-release-unsigned.apk` | 3,910,380 | 4,143,132 | +232,752 B (+227.3 KiB) |
| `app-debug.apk` | 14,354,309 | 15,421,209 | +1,066,900 B (+1,041.9 KiB) |

Bundled font + OFL `res/` zip payload in release APK: 466,259 B uncompressed / 212,703 B compressed.

## Screenshots (`1.0x` and `1.5x` Font Scale)
Captured on `emulator-5554` (`1080x2400 @ 420dpi`, API 34):
- Before (`origin/main` `6f99f2f`): [`docs/ui-redesign/pr1/before/`](before/)
- After (PR 1): [`docs/ui-redesign/pr1/after/`](after/)

Screens captured at `-100` (`1.0x`) and `-150` (`1.5x`): `ui-welcome`, `ui-chat-empty`, `ui-chat-active`, `ui-plan`, `ui-tasks-today`, `ui-history`, `ui-settings`.

## Performance (`dumpsys gfxinfo`, `emulator-5554` SwiftShader)
Measured via standalone `UiRedesignPerfBenchmarkTest`:
- **Typing (40 chars):**
  - Before (`origin/main`): 49 frames, 29 janky (59.18%), p50 17ms, p90 40ms, p95 61ms, p99 113ms, GPU p50 8ms
  - After (PR 1): 52 frames, 35 janky (67.31%), p50 21ms, p90 53ms, p95 85ms, p99 150ms, GPU p50 8ms
- **Scroll (30 turns, 5 swipes down + 5 up):**
  - Before (`origin/main`): 22 frames, 21 janky (95.45%), p50 77ms, p90 200ms, p95 300ms, p99 350ms, GPU p50 15ms
  - After (PR 1): 22 frames, 19 janky (86.36%), p50 89ms, p90 250ms, p95 250ms, p99 300ms, GPU p50 9ms
