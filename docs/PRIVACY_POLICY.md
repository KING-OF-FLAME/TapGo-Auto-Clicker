# TapGo - Auto Clicker — Privacy Policy

_Effective date: 30 September 2026_

This policy explains how the Android app **TapGo - Auto Clicker** ("TapGo", "we") handles information. TapGo is developed by the owner of the `king-of-flame` GitHub account ("the developer"). Contact: **mr.yashraj5233@gmail.com**.

## Summary
- No account, no sign-in, and no TapGo servers. We do not operate any backend.
- Your workflows and settings are stored **only on your device** and are excluded from cloud backup.
- TapGo's Accessibility service performs only the gestures you configure and start. It **does not read, collect or share screen content**.
- Free users see ads served by **Google AdMob**. AdMob and Google's consent tool process data as described below. Buying *Remove Ads* or *Pro* stops ad requests.
- Purchases are processed by **Google Play**.

## 1. Information stored on your device
| Data | Purpose | Leaves the device? |
|---|---|---|
| Workflows (names, step types, on-screen positions stored as percentages, timings, repeat settings) | Run and edit your automations | No. Only if **you** export a file, which is saved where you choose. |
| Preferences (theme, safety limits, Quick Auto Click settings, whether you accepted the Accessibility notice) | App behaviour | No |
| Cached purchase status | Keep Pro/Remove Ads working offline | No |

This data is removed when you uninstall TapGo or clear its storage. Android backup and device-transfer are disabled for TapGo.

## 2. Accessibility Service
TapGo uses Android's AccessibilityService API **only** to:
1. perform the tap, double-tap, swipe, hold and wait steps that you create and explicitly start; and
2. display TapGo's floating Play/Pause/Stop controls and target markers.

The service is configured so that it **cannot retrieve window content** and receives no accessibility events. TapGo does not read what is on your screen, does not record the screen or keystrokes, does not observe which apps you use, and never decides on its own what to press. **No data obtained through the Accessibility Service is collected, stored off your device, or shared with anyone.** Automation never starts by itself: it starts only when you press Play, or at a time you set yourself with Scheduled start (which you can turn off at any time). The optional Watch Me recorder notes only where you touch TapGo's own recording layer, only while you are recording, so it can repeat those touches; the recording is saved as a workflow on your device and never leaves it. Run history (when each run started and ended, how long it took, how many cycles and gestures it completed, why it stopped and, for failures, which step failed), workflow chains, schedules and "run until" rules are also stored only on your device. A battery-level stop rule reads the battery percentage on the device only. If you allow notifications, TapGo only uses them to tell you that a scheduled run was skipped. You are shown this explanation in the app and must agree before TapGo opens Android's Accessibility settings; you can decline or withdraw consent and switch the service off at any time.

## 3. Advertising (Google AdMob and User Messaging Platform)
If you have not purchased *Remove Ads* or *Pro*, TapGo shows ads provided by Google AdMob on some in-app screens (a native ad card on Home and banners on a few other screens). TapGo does not show full-screen ads. Ads are never shown in the floating controls, over other apps, or while automation is running.

Where required by law (for example in the EEA, UK and Switzerland, and for certain US state privacy laws), Google's User Messaging Platform asks for your consent or choices before ads are requested. You can change your choices later in **Settings → Ad privacy choices** when available.

Google may collect and process, for example: device identifiers such as the **Android advertising ID**, IP address and approximate location derived from it, device and app information, ad interaction data, and diagnostics — for advertising, measurement, analytics and fraud prevention. Depending on your consent and region, ads may be personalized. See:
- How Google uses information from sites or apps that use its services: https://policies.google.com/technologies/partner-sites
- Google Privacy Policy: https://policies.google.com/privacy

You can reset or delete your advertising ID in Android Settings → Google → Ads (or Privacy → Ads).

## 4. Purchases (Google Play Billing)
Purchases of *Remove Ads Lifetime* and *Pro Lifetime* are processed by Google Play. TapGo receives the purchase status, product ID and a purchase token from Google Play to unlock features; payment details are handled by Google and never received by TapGo. Google Play's privacy policy applies.

## 5. What we do not do
- We do not sell personal data.
- We do not include analytics or crash-reporting SDKs of our own.
- We do not request location, contacts, camera, microphone, SMS, call logs or files access (import/export uses Android's file picker, which only gives access to the file you choose).

## 6. Children
TapGo is not directed to children under 13 (or the equivalent minimum age in your country) and is not designed for them.

## 7. Security
Data stays in TapGo's private app storage protected by Android's application sandbox. Exported workflow files are plain JSON and are protected only by where you store them.

## 8. Your rights
Because the developer does not hold any of your data, access or deletion requests concerning TapGo's own data are fulfilled by clearing TapGo's storage or uninstalling. For data processed by Google (ads, purchases), use Google's tools and policies linked above. You may contact us with any privacy question.

## 9. Changes
We will update this policy when the app's data practices change and revise the effective date above. Material changes will be highlighted in the app's release notes.
