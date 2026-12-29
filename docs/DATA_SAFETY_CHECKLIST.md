# Google Play Data Safety & Policy Preparation Checklist

> Complete and verify against the **final release artifact** (including all merged transitive SDKs) before submitting to Google Play Console. This checklist does not constitute legal advice or automatic compliance approval.

## 1. Permissions Audit (Merged Manifest Verification)

Verify with `aapt2 dump permissions` or Android Studio Merged Manifest viewer before release:

| Permission | Status | Justification |
|---|---|---|
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Declared on service | Core feature: detect user-selected app alerts and removal |
| `POST_NOTIFICATIONS` | Declared | Post local reminder notifications on Android 13+ |
| `RECEIVE_BOOT_COMPLETED` | Declared | Reschedule active reminders after reboot / app update |
| `VIBRATE` | Declared | Haptic feedback for vibration-only and preview alerts |
| `USE_FULL_SCREEN_INTENT` | Optional (off by default in app settings) | Used only when the user turns on Alarm-style full-screen alerts (checked with `canUseFullScreenIntent()` on Android 14+) |
| `SYSTEM_ALERT_WINDOW` | Optional (off by default) | Only used when user opts into the floating quick-resolve icon |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Declared | Solely for optional AdMob, UMP consent, and Play Billing |
| `AD_ID` / `ACCESS_ADSERVICES_*` | Merged from `play-services-ads` | Consent-gated advertising & Privacy Sandbox attribution |
| `com.android.vending.BILLING` | Merged from `billing-ktx` | Optional lifetime PingBack Pro purchase |
| `WAKE_LOCK` / `FOREGROUND_SERVICE` | Merged from `work-runtime-ktx` | Used internally by WorkManager; app runs no permanent foreground service |
| `QUERY_ALL_PACKAGES` | **NOT declared** | Avoided by discovering apps from posted notifications |
| `READ_CALL_LOG` / `READ_SMS` / `RECEIVE_SMS` / `READ_CONTACTS` | **NOT declared** | Not needed |
| `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` | **NOT declared** | Uses inexact one-shot `AlarmManager` |
| `ACCESS_BACKGROUND_LOCATION` / `ACCESSIBILITY` | **NOT declared** | Not needed |

> Note: Google Play reviews apps using `SYSTEM_ALERT_WINDOW` carefully. Ensure the store listing and in-app disclosure clearly state the floating quick-resolve icon is optional and user-initiated — or strip `SYSTEM_ALERT_WINDOW` from the Play release flavor if you decide not to ship the optional overlay on Play.

## 2. Google Play User Data & Prominent Disclosure

- [ ] Explicit prominent disclosure screen shown **before** launching `ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- [ ] Requires explicit affirmative action (checkbox + button) before opening Android settings.
- [ ] Clearly explains what metadata is observed, why access is needed, that processing is local, that notification text is not uploaded/sold, and that access can be revoked anytime.
- [ ] `allowBackup="false"` and `data_extraction_rules.xml` exclude local DB and DataStore from cloud backups.
- [ ] No private notification titles, bodies, sender names, or phone numbers stored or logged.

## 3. Data Safety Form Preparation (Google Play Console)

PingBack's own code collects **zero** data off-device. However, if shipping the **free tier with Google Mobile Ads (AdMob) + UMP + Play Billing**, you must disclose data collected by those Google SDKs per Google's official SDK Data Safety guides:

- **Device or other IDs** (Advertising ID — via AdMob, optional/consent-gated in EEA/UK)
- **Approximate location** (IP-derived by AdMob)
- **App activity / App interactions** (ad impressions/clicks via AdMob; purchase history via Google Play Billing)
- **App info and performance / Diagnostics** (SDK crash/performance diagnostics if emitted by AdMob; note that Google Mobile Ads / Play Services creates a local `com.google.android.datatransport.events` SQLite cache in app storage)
- Verify exact current declarations against:
  - Google Mobile Ads SDK Data Safety Guide
  - Google Play Billing Library Data Safety Guide
  - Google UMP SDK documentation

## 4. AdMob & UMP Consent Compliance (GDPR / UK GDPR / ePrivacy)

- [ ] Production AdMob App ID & Banner Ad Unit ID supplied via `-PPINGBACK_RELEASE_ADMOB_APP_ID` and `-PPINGBACK_RELEASE_BANNER_AD_UNIT_ID` (never test IDs in release!).
- [ ] `MobileAdsInitProvider` removed from manifest so SDK never auto-initializes before UMP consent.
- [ ] `DELAY_APP_MEASUREMENT_INIT=true` set in manifest.
- [ ] Configure GDPR/UK GDPR & US state privacy messages in AdMob Console (Privacy & messaging tab).
- [ ] Confirm `Ad privacy choices` row appears in **Settings → Privacy** when `privacyOptionsRequired == true` (test using UMP debug geography EEA).
- [ ] Confirm ads never show in notifications, sounds, onboarding, permission screens, or floating overlay.
- [ ] Verify offline app launch shows no broken ad placeholder and keeps 100% of core features functional.

## 5. Google Play Billing Checklist

- [ ] Create one-time non-consumable in-app product in Play Console matching `PINGBACK_PRO_PRODUCT_ID` (default: `pingback_pro_lifetime`).
- [ ] Test purchase, pending purchase, cancellation, already-owned, and **Restore purchase** on a Play Console License Testing account.
- [ ] Verify Pro unlock disables ads and unlocks extra tones, custom quiet windows, advanced repeat limits, notification filters, and on-device insights.
- [ ] Verify core reminder monitoring stays free.

## 6. Target API & Release Build

- [ ] `targetSdk = 36` (Android 16 — meets Google Play 2026 requirement for phones/tablets).
- [ ] `isMinifyEnabled = true`, `isShrinkResources = true` with tested R8 rules in `app/proguard-rules.pro`.
- [ ] Configure release signing via CI environment variables (`PINGBACK_KEYSTORE_PATH`, `PINGBACK_KEYSTORE_PASSWORD`, `PINGBACK_KEY_ALIAS`, `PINGBACK_KEY_PASSWORD`) — never commit keystores or secrets.
- [ ] Host finalized Privacy Policy publicly and add its URL to Play Console App Content → Privacy policy.
- [ ] Complete physical-device testing across Doze, reboot, notification removal, update idempotency, audio/DND behavior, and theme switching.
