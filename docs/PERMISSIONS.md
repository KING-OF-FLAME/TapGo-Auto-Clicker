# Permissions inventory

TapGo's own manifest declares only the three permissions needed for **Scheduled start** (below); everything else in the final APK is merged from Google SDKs. Verify the merged list for every release with:

```bash
./gradlew :app:processReleaseMainManifest
cat app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml | grep uses-permission
# or: aapt2 dump permissions app-release.apk / bundletool dump manifest --bundle app-release.aab
```

| Permission / capability | Source | Why | Data it can access | Play declaration impact |
|---|---|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` (protects our service; granted only by the user in Settings → Accessibility) | App (service declaration) | Perform the user's configured gestures via `dispatchGesture`; host floating controls via `TYPE_ACCESSIBILITY_OVERLAY` | Ability to inject gestures. `canRetrieveWindowContent=false`, no event types, no key filtering — the service cannot read screen content | **AccessibilityService declaration** in Play Console + prominent disclosure + video. See `ACCESSIBILITY_DECLARATION_DRAFT.md` |
| `SCHEDULE_EXACT_ALARM` | App | Start a scheduled workflow on time. Not granted by default on Android 14+; the Schedules screen links to "Alarms & reminders" and falls back to inexact alarms | None | None (only `USE_EXACT_ALARM` is restricted; TapGo does not use it) |
| `RECEIVE_BOOT_COMPLETED` | App | Re-arm the user's schedules after a reboot | None | None |
| `POST_NOTIFICATIONS` (runtime, optional) | App | Tell the user when a scheduled run was skipped (phone locked, service off). Asked only from the Schedules screen; the reason is also in Run history | None | None |
| `INTERNET` | Mobile Ads, UMP, Play Billing | Load ads/consent forms; talk to Google Play | Network access | Data safety (SDK data flows) |
| `ACCESS_NETWORK_STATE` | Mobile Ads / Billing | Check connectivity before requests | Network state | None beyond Data safety |
| `com.google.android.gms.permission.AD_ID` | Mobile Ads | Advertising ID for ads, measurement, frequency capping, fraud prevention | Advertising ID | **Advertising ID declaration** = Yes (Advertising/marketing, Analytics, Fraud prevention). Data safety: Device or other IDs |
| `com.android.vending.BILLING` | Play Billing | In-app purchases | Purchase status | Data safety: Purchase history (collected by Google Play) |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` (possible) | WorkManager / measurement transitively via Mobile Ads | SDK background work | None for TapGo | Confirm in merged manifest; no separate declaration needed unless `FOREGROUND_SERVICE_*` types appear |

## Deliberately NOT requested
* **`SYSTEM_ALERT_WINDOW` ("Display over other apps")** — not needed. The floating controls are owned by the accessibility service and use `TYPE_ACCESSIBILITY_OVERLAY`. This removes a second sensitive permission and its education screen. (The master plan's "overlay permission education" is therefore satisfied by the Help & permissions screen, which explains why no overlay permission is requested.)
* Foreground service — not needed: runs, chains and scheduled starts all execute inside the accessibility service, which the system keeps bound while it is enabled. The in-overlay Stop button and the Home "Stop" card provide emergency stop.
* Storage permissions — import/export uses the Storage Access Framework (user picks the file).
* Camera, microphone, location, contacts, SMS, phone, calendar, `QUERY_ALL_PACKAGES` — never.

## If you add a permission
Update this file, the privacy policy, the Data safety draft and the in-app Privacy screen in the same change.
