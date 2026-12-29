# Design Export to Jetpack Compose Mapping

> **Source notice**: Live Figma MCP (`antigravity-plugins-partners/plugin/figma`) was not installed in this environment. All screens were inspected directly from the 16 supplied PNG exports inside `Design_inspo/` (`392 x 854 px` Light and Dark variants), and exact color hex tokens and spacing measurements were extracted programmatically from those pixels.

## Design Token Mapping (`PingBackPalette.kt`)

| Role | Light Hex | Dark Hex | Sampled Source |
|---|---|---|---|
| Screen canvas (`background`) | `#F8F8FE` | `#11131B` | `Home · Light/Dark.png` |
| Card & bottom bar (`surface`) | `#FFFFFF` | `#191C27` | `Home · Light/Dark.png` |
| Subtle tile / input / banner (`surfaceSubtle`) | `#EEF0FA` | `#212635` | `Home`, `Apps`, `Activity` |
| Primary accent & CTA (`primary`) | `#3D50B2` | `#B8C5FF` | `Home`, `App Rules`, `Pro` |
| On-primary text/icon (`onPrimary`) | `#FFFFFF` | `#161E48` | `Home`, `App Rules`, `Pro` |
| Highlight card / active pill (`primaryContainer`) | `#E1E7FF` | `#2D3450` | `Home` nav pill, `App Rules`, `Quiet Hours`, `Pro` |
| Hairline border & divider (`outline`) | `#DDE1EF` | `#33384A` | All grouped cards |
| Primary text (`onBackground` / `onSurface`) | `#191D32` | `#F0F1FA` | All screens |
| Secondary text & icons (`onSurfaceVariant`) | `#555D75` | `#ABB1C6` | All screens |

## Screen-by-Screen Mapping

| App Screen / Route | Source Export(s) | Compose Entry Point | Module | Key Matched Elements |
|---|---|---|---|---|
| Home Dashboard (`home`) | `Home · Light.png`, `Home · Dark.png` | `DashboardScreen` | `:feature:dashboard` | Brand pulse mark + `ON DEVICE` pill, hero monitoring card with dashed/arc pulse ring + Pause pill CTA, 3 stat tiles (`06`, `02`, `10:45`), Recent activity card, Quick config pair, privacy banner + discreet adaptive AdMob slot (collapses to 0dp when Pro/offline) |
| Monitored Apps (`apps`) | `Apps · Light.png`, `Apps · Dark.png` | `AppSelectionScreen` | `:feature:appselection` | Large title + subtitle, pill search bar, 3 filter chips (`All apps`, `Monitoring · N`, `New · M`), Monitoring grouped card with sliders button + custom switch, Recently detected card, permission & empty states |
| App Rules (`app_rules/{packageName}`) | `App Rules · Light.png`, `App Rules · Dark.png` | `AppRulesScreen` | `:feature:rules` | `← Monitored apps` header, highlighted app toggle card, `REPEAT`, `ALERT`, `STOP & SNOOZE` grouped cards, privacy banner, `Save rules` pill button + bottom-sheet pickers |
| Activity (`activity?tab=...`) | `Activity · Light.png`, `Activity · Dark.png` | `ActivityScreen` | `:feature:activity` | Segmented `Active · N` / `History` pill bar, Needs attention cards with tonal `Snooze` + outlined `Dismiss` pills, Earlier today grouped card, grouped History + Pro local Insights card, privacy banner |
| Quiet Hours (`quiet_hours`) | `Quiet Hours · Light.png`, `Quiet Hours · Dark.png` | `QuietHoursScreen` | `:feature:quiethours` | `← Settings` header, highlighted toggle card, 7-day weekly chip selector, side-by-side `Starts`/`Ends` time cards with `TimePickerDialog`, `NEXT QUIET PERIOD` card, bell info banner, `Save schedule` button, additional Pro windows below fold |
| Sound Studio (`sound_studio`) | `Sound Studio · Light.png`, `Sound Studio · Dark.png` | `SoundStudioScreen` | `:feature:settings` | `← Settings` header, highlighted preview card with circular play button + live animated waveform, exact 5 core profiles (`Classic beep`, `Soft chime`, `Strong alert`, `Vibration only`, `Silent`), real WAV tone playback + haptics, shield info banner, `Use this profile` button, 3 Pro tones below fold |
| Settings (`settings`) | `Settings · Light.png`, `Settings · Dark.png` | `SettingsRoute` | `:feature:settings` | Highlighted Pro promo card, `ACCESS & RELIABILITY`, `REMINDERS`, `PRIVACY & APPEARANCE` grouped cards with live status/summaries, footer version row, bottom-sheet pickers for retention & theme |
| PingBack Pro (`pro`) | `Pro · Light.png`, `Pro · Dark.png` | `ProRoute` | `:feature:settings` | `← Settings` header, highlighted `PINGBACK PRO` hero card, `WHAT YOU UNLOCK` 6-item grouped card, free-tier guarantee banner, `View purchase options` (live Play Billing price when loaded), `Restore purchase` action |

### Additional Required Functional Screens (Built with Same Tokens & Components)
- **Onboarding & Notification Access Disclosure** (`:feature:onboarding`) — 3-step welcome, explicit affirmative notification disclosure, and `POST_NOTIFICATIONS` permission flow.
- **Permissions** (`:feature:settings` → `PermissionsRoute`) — Notification access, post notifications, and optional overlay status with `ON_RESUME` revalidation.
- **Battery Reliability** (`:feature:settings` → `BatteryReliabilityRoute`) — Neutral Doze / background restriction info and system settings shortcut.
- **Reminder Defaults & Optional Floating Icon** (`:feature:settings` → `ReminderDefaultsRoute`) — Global pause, baseline defaults, and opt-in Floating quick-resolve icon toggle + disclosure dialog.
- **Privacy** (`:feature:settings` → `PrivacyRoute`) — On-device storage breakdown, retention selector, history deletion, full local reset, UMP Ad privacy choices (when required), and offline privacy policy summary.
- **Optional Floating Quick-Resolve Overlay** (`:app` → `FloatingIconManager`) — Movable PingBack pulse bubble with badge count + quick Snooze/Dismiss panel styled with exact Light/Dark palette.

## Verification Notes
Verified on `Medium_Phone_API_37.0` (`1080 × 2400`, density `420`, Android 16/17 Play Store image) across both **Light** and **Dark** themes:

- All 8 Figma-exported screens (`Home`, `Apps`, `App Rules`, `Activity`, `Quiet Hours`, `Sound Studio`, `Settings`, `Pro`) and the 3-step `Onboarding & Notification Access Disclosure` flow were captured and inspected side-by-side against `Design_inspo/*.png`.
- **Adjustments applied after visual review**:
  - Added a `1dp` hairline divider and `12dp` footer spacing above pinned primary CTA buttons on `App Rules`, `Quiet Hours`, and `Sound Studio` so scrolled content is cleanly separated from the button.
  - Tightened `ProScreen` vertical spacing and added `minHeight = 50.dp` on `PingBackListRow` for the 6 unlock items so all 6 rows and the free-tier lock banner fit completely above `View purchase options` without clipping.
- **Confirmed live runtime behavior**:
  - `PingBackNotificationListenerService` bound and discovered real apps (`Shell`, `Android System`, `System UI`) without `QUERY_ALL_PACKAGES` and ignored unselected apps.
  - Sentinel notification titles/bodies (`SECRET_TITLE_999`, `SECRET_BODY_DO_NOT_STORE_12345`, `LIVE_SECRET_TITLE`, `LIVE_SECRET_BODY_42`) never appeared anywhere in `pingback.db` or `pingback.db-wal`.
  - Two distinct inexact one-shot `AlarmManager` `RTC_WAKEUP` alarms (`repeatInterval=0`) fired on schedule, posting `CATEGORY_REMINDER` / `VISIBILITY_PRIVATE` notifications with 2 actions (`Snooze` and `Dismiss`) on channel `pingback_soft_chime_vib_v1`.
  - Live `Snooze` (+15 min), `Dismiss`, and `History` population (`Dismissed`, `Snoozed until 11:52`, `Reminder sent`) updated seamlessly.
  - Adaptive AdMob test banner loaded and rendered cleanly on the Home dashboard in debug builds with `SPONSORED` labeling and zero overlap over critical controls.
  - Physical-device verification across OEM battery savers, DND/ring volume transitions, Play Console License Testing, and live reboot recovery remains recommended prior to Play Store rollout.

## v2 Craft & Pro UX Enhancements
- **Procedural mathematical canvas (`PingBackMathBackdrop.kt`)**: GPU-cached (`drawWithCache`) subtle background textures behind every screen with 4 customizable styles persisted in DataStore (`Harmonic waves`, `Lissajous curves`, `Golden spiral`, `Minimal solid`) and 3 intensity levels (`Subtle`, `Balanced`, `Artistic`).
- **Live Canvas Pattern Picker (`SettingsScreen.kt`)**: 2×2 sheet with miniature artwork swatches, formula captions, and instant background updates.
- **Per-screen artistic focal variants**: `HERO` (Home/Onboarding), `CATALOG` (Apps), `TIMELINE` (Activity), `ORBIT` (Quiet Hours), `WAVE` (Sound Studio), `SUBTLE` (Settings/Pro/Rules/sub-screens).
- **Pro UX upgrades**:
  - Home hero detects active quiet hours and animates status transitions (`Alerts hushed · Tracking silently until HH:mm`).
  - App Rules includes 1-tap smart presets (`Urgent`, `Balanced`, `Gentle`, `Single nudge`), per-app pause toggle, custom `1–120 min` sliders for interval & snooze, and a live plain-English summary banner.
  - Quiet Hours includes `Weekdays` / `Weekends` / `Every day` quick presets, total duration badge (`9h 00m`), and a 24-hour visual day/night timeline bar.
  - Activity adds compact `Snooze all` / `Dismiss all` batch controls when 2+ reminders are active (with confirmation dialog for dismiss-all) and smooth tab crossfades.
  - Tactile haptic feedback across toggles, presets, pause/resume, snooze/dismiss, save actions, and previews.
- **v2 Emulator Verification**: Re-verified on `Medium_Phone_API_37.0` with `DomainLogicTest` (`12/12`), `ReminderEngineTest` (`9/9`), and `PingBackUiTest` (`9/9`, `5.913s`), plus 15 visual showcase screenshots across Light/Dark themes and all mathematical patterns.
