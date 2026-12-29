# PingBack Privacy Policy (Draft for Release Review)

> **Status**: Draft template for publisher review prior to Google Play submission. Replace bracketed placeholders (`[Developer / Entity Name]`, `[Contact Email]`, `[Effective Date]`, `[Website URL]`) and consult qualified legal counsel to confirm compliance with GDPR, UK GDPR, ePrivacy, CCPA/CPRA, and other applicable jurisdictions.

**Effective date**: [Effective Date]  
**App**: PingBack (Android)  
**Publisher**: [Developer / Entity Name]  
**Contact**: [Contact Email]

## 1. Summary

PingBack is an **offline-first** Android notification reminder utility. Core monitoring, scheduling, rules, quiet hours, and reminder history run locally on your device without an account or cloud backend.

PingBack does **not** store, read, upload, or sell message bodies, notification titles, conversation content, phone numbers, contacts, call logs, or SMS content.

## 2. Notification Access & Data Processed Locally

When you explicitly grant **Android Notification Access**, PingBack observes notification posted/removed events solely to deliver repeat reminders for applications you choose to monitor.

### Metadata processed strictly on-device:
- Source application **package name** and **display label** (and icon rendered from Android `PackageManager` at runtime).
- Coarse Android notification **category** (e.g., `missed_call`, `msg`, `email`, or general).
- **Timestamps** (when first detected, received, reminded, snoozed, cleared, or dismissed).
- **Reminder state & counters** (number of reminders sent, next scheduled time, pause/snooze status).
- A **SHA-256 hash** of Android's notification key (`sbn.key`) used only for idempotent update/removal matching.

### Data PingBack intentionally does NOT access or collect:
- Notification titles, message text, conversation bodies, images, or sender names.
- Phone numbers, call logs (`READ_CALL_LOG`), SMS messages (`READ_SMS` / `RECEIVE_SMS`), or contacts (`READ_CONTACTS`).
- Full installed app inventory (`QUERY_ALL_PACKAGES`). Apps are discovered only when they post notifications after Notification Access is enabled.
- Location data or Accessibility data.

You may revoke Notification Access at any time in **Android Settings → Notification access** or from **PingBack → Settings → Permissions**.

## 3. Retention and Local Deletion Controls

- All monitoring data is stored locally in PingBack's on-device Room database and DataStore (`allowBackup="false"`, excluded from cloud backup and device transfer).
- You can configure automatic **History retention** (`7`, `14`, `30`, `90` days, or `Until cleared`) under **Settings → History retention**.
- You can permanently delete history or **reset all local PingBack data** at any time under **Settings → Privacy**.
- Uninstalling PingBack deletes all locally stored app data.

## 4. Optional Overlay Permission (Floating Quick-Resolve Icon)

PingBack offers an **optional** floating quick-resolve icon (disabled by default). If you choose to turn it on, Android requires the **Display over other apps** (`SYSTEM_ALERT_WINDOW`) permission. The overlay displays only local reminder counts and Snooze/Dismiss controls for active reminders. It never displays advertisements and hides automatically when no active reminders exist.

## 5. Advertising & Consent (Free Version)

The core reminder engine requires no internet connection. The free version includes a discreet adaptive banner placement powered by **Google Mobile Ads (AdMob)**, initialized only after evaluating consent using the **Google User Messaging Platform (UMP) SDK**.

- Depending on your region (such as the EEA, UK, or Switzerland) and consent choice, Google's advertising SDK may process device identifiers (e.g., Advertising ID), coarse IP-derived location, diagnostics, and ad interaction data as described in [Google's Privacy & Terms](https://policies.google.com/technologies/partner-sites).
- Where required, you can update your advertising consent preferences at any time via **PingBack → Settings → Privacy → Ad privacy choices**.
- Ads are **never** shown inside Android notifications, reminder sounds, onboarding, permission flows, or the optional floating icon.
- Purchasing the optional one-time **PingBack Pro** unlock removes ads.

## 6. In-App Purchases (Google Play Billing)

Optional lifetime **PingBack Pro** purchases are processed solely by **Google Play Billing**. PingBack does not collect or store payment card details. Purchase entitlement is verified through Google Play.

## 7. Security

- Minimal permissions and data minimization.
- SHA-256 hashing of notification keys before local storage.
- No sensitive content logged in application logs.
- No developer-operated remote servers receiving notification data.

## 8. Children's Privacy

PingBack is not directed at children under 13 (or the applicable minimum age in your jurisdiction).

## 9. Changes to This Policy

We will update this policy if PingBack's data practices change and publish the updated version with a new effective date.

## 10. Your Rights & Contact

Depending on your location (GDPR/UK GDPR, CCPA/CPRA, etc.), you may have rights to access, delete, restrict, or withdraw consent regarding data processed by third-party advertising SDKs. Local PingBack data can be viewed and deleted directly on your device. For questions, contact **[Contact Email]**.
