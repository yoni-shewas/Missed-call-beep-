# PingBack

An offline-first native Kotlin Android notification reminder application built with Jetpack Compose, Material 3, Room, DataStore, Hilt, WorkManager, inexact one-shot `AlarmManager` scheduling, Google Mobile Ads + UMP consent, and Google Play Billing.

Visual design follows the supplied Figma PNG exports in `Design_inspo/` (16 Light & Dark screens, `392 x 854 px`). See [docs/FIGMA_MAPPING.md](docs/FIGMA_MAPPING.md) for the exact token and screen mapping.

## Architecture (18 Gradle Modules)

```
:app                          Application shell, Navigation Compose, release R8 config, optional FloatingIconManager
:core:model                   Pure Kotlin domain models, repository interfaces, NotificationFilter, QuietHoursCalculator, ReminderPolicyEvaluator, HistoryRetentionCalculator
:core:designsystem            Exact Light/Dark palette tokens, typography, custom vector icons, reusable Compose components
:core:database                Room DB (TrackedApplication, ApplicationRule, ActiveReminder, ReminderHistory, QuietHoursSchedule, UserPreferences)
:core:datastore               DataStore preferences for onboarding, disclosure, and verified Pro snapshot
:core:permissions             NotificationListener, POST_NOTIFICATIONS, overlay, and battery restriction status + settings intents
:core:notifications           Synthesized WAV notification tones, NotificationChannels, reminder poster with Snooze/Dismiss actions, MediaSoundPreviewPlayer
:core:scheduler               Inexact one-shot AlarmManager scheduler, BootCompletedReceiver, WorkManager RetentionCleanupWorker
:core:ads                     Google Mobile Ads SDK + UMP consent repository + self-collapsing adaptive banner Composable
:core:billing                 Google Play Billing 9.2.1 integration for optional lifetime Pro unlock
:service:notificationlistener NotificationListenerService + mutex-guarded ReminderEngineImpl
:feature:onboarding           3-step onboarding + prominent Notification Access disclosure + POST_NOTIFICATIONS
:feature:dashboard            Home dashboard screen
:feature:appselection         Discovered-apps selection screen (no QUERY_ALL_PACKAGES)
:feature:rules                Per-app rule configuration screen
:feature:activity             Active reminders (Snooze/Dismiss) and History + local Insights screen
:feature:quiethours           Weekly quiet hours schedule + TimePicker dialogs + multi-window Pro support
:feature:settings             Settings, Pro, Sound Studio, Reminder Defaults (incl. optional Floating Icon), Permissions, Battery Reliability, Privacy
```

## Privacy & Permissions

PingBack operates with minimal permissions and zero cloud backend for core features:

- **No** `QUERY_ALL_PACKAGES` (apps are discovered as notifications arrive after Notification Access is enabled).
- **No** `READ_CALL_LOG`, `READ_SMS`, `RECEIVE_SMS`, `READ_CONTACTS`, Accessibility, or location permissions.
- **No** `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM` (uses inexact one-shot `AlarmManager.setAndAllowWhileIdle`).
- **No** permanent foreground service.
- **No** storage or logging of message bodies, notification titles, conversation text, or phone numbers. Source notification keys are SHA-256 hashed before Room storage.
- `allowBackup="false"` with explicit backup/device-transfer exclusions.
- Optional **Floating quick-resolve icon** (`SYSTEM_ALERT_WINDOW`) is **off by default**, gated behind an explicit explanation dialog, displays zero ads, and hides automatically when no active reminders remain.

## Toolchain & Setup

- **JDK**: 17 (e.g., Temurin 17; pass `JAVA_HOME` if your default Java is newer).
- **Android SDK**: `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`.
- **Gradle**: 8.14.3, **AGP**: 8.13.2, **Kotlin**: 2.2.21, **KSP**: 2.2.21-2.0.5.

### Debug Build & Tests

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-temurin-jdk

# Build debug APK (uses official Google sample AdMob test IDs in debug only)
./gradlew :app:assembleDebug

# Run unit tests across modules
./gradlew :core:model:test :core:notifications:testDebugUnitTest :service:notificationlistener:testDebugUnitTest

# Run Android lint
./gradlew :app:lintDebug :app:lintVitalRelease

# Run Compose UI & Room DB tests on a connected emulator or device
./gradlew :app:connectedDebugAndroidTest
```

### CI/CD (GitHub Actions)

Two workflows live under `.github/workflows/`:

- **[ci.yml](.github/workflows/ci.yml)**: Runs on pushes to `main`/`develop`, pull requests to `main`, and manual dispatch. Validates the Gradle wrapper, executes all unit tests + Android Lint, builds debug/androidTest/release APKs, enforces an automated release audit (no forbidden permissions, `allowBackup=false`, zero test AdMob IDs in release), and runs Compose UI + Room instrumented tests on an API 35 emulator.
- **[release.yml](.github/workflows/release.yml)**: Runs on `v*.*.*` tag pushes or manual dispatch. Re-runs unit tests, optionally decodes signing secrets (`PINGBACK_KEYSTORE_BASE64`, `PINGBACK_KEYSTORE_PASSWORD`, `PINGBACK_KEY_ALIAS`, `PINGBACK_KEY_PASSWORD`), injects production AdMob secrets (`PINGBACK_RELEASE_ADMOB_APP_ID`, `PINGBACK_RELEASE_BANNER_AD_UNIT_ID`), audits the release APK, uploads AAB/APK + R8 `mapping.txt`, creates a draft GitHub Release on tag pushes, and deletes the temporary keystore in `always()`.

### Release Build Configuration

Release builds **never** embed Google test ad unit IDs. Supply production AdMob IDs and signing credentials via Gradle properties / environment variables:

```bash
export PINGBACK_KEYSTORE_PATH=/path/to/release.jks
export PINGBACK_KEYSTORE_PASSWORD=***
export PINGBACK_KEY_ALIAS=***
export PINGBACK_KEY_PASSWORD=***

gradle :app:bundleRelease \
  -PPINGBACK_RELEASE_ADMOB_APP_ID=ca-app-pub-xxxxxxxxxxxxxxxx~yyyyyyyyyy \
  -PPINGBACK_RELEASE_BANNER_AD_UNIT_ID=ca-app-pub-xxxxxxxxxxxxxxxx/zzzzzzzzzz \
  -PPINGBACK_PRO_PRODUCT_ID=pingback_pro_lifetime
```

If release AdMob IDs are omitted, `BuildConfig.ADMOB_CONFIGURED` evaluates to `false` and ads stay completely disabled without crashing (`MobileAdsInitProvider` is removed so initialization only happens after UMP consent and configuration checks).

## Compliance & Design Documentation

- [docs/FIGMA_MAPPING.md](docs/FIGMA_MAPPING.md) — Screen-to-export mapping and exact color tokens.
- [docs/PRIVACY_POLICY_DRAFT.md](docs/PRIVACY_POLICY_DRAFT.md) — Draft privacy policy for review before Play submission.
- [docs/DATA_SAFETY_CHECKLIST.md](docs/DATA_SAFETY_CHECKLIST.md) — Google Play Data Safety, permissions, AdMob/UMP, and Billing pre-release checklist.

## Limitations & Notes

- **Inexact alarms & Doze**: Android may shift one-shot inexact reminders during Doze or under aggressive OEM battery savers.
- **Missed-call classification**: PingBack inspects Android's standard `Notification.CATEGORY_MISSED_CALL` (and coarse package fallback) without reading call logs, so vendor dialers that omit the category are supported through generic per-app monitoring.
- **Live Figma MCP**: This implementation used the supplied `Design_inspo/` PNG exports because the Figma MCP plugin was not installed.
