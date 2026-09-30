# Notes for Google Play reviewers

_Paste (shortened) into Play Console → App content → App access → "All or some functionality is restricted" → instructions, and into the Accessibility declaration notes._

**No login is required.** All features are available without an account.

**What TapGo does:** TapGo is an auto clicker / gesture workflow builder. Users place targets or build a timeline of tap, swipe, hold and wait steps, then press Play in TapGo's floating controls. TapGo repeats only those configured steps.

**Accessibility Service use:** `dispatchGesture` to perform the user's configured gestures, and `TYPE_ACCESSIBILITY_OVERLAY` to show floating Play/Pause/Stop controls. `canRetrieveWindowContent=false`, no accessibility events are requested, no key events are filtered, `isAccessibilityTool` is not set. No data is collected or shared through the API. A prominent in-app disclosure with "I agree, continue" / "Decline" is shown before Accessibility settings are opened, and can be reopened in Settings → Accessibility permission.

**Steps to test:**
1. Install and open TapGo → Get started → Continue → read the Accessibility permission screen → **I agree, continue** → **Open Accessibility settings** → Installed/Downloaded apps → **TapGo gestures** → On → Allow → return to TapGo → Finish.
2. Home → **Quick Auto Click** → **Show floating controls**. TapGo moves to the background and shows controls and target "1".
3. Open any app (e.g. Settings), drag target 1 over a list item, press ▶. TapGo taps it repeatedly every 500 ms.
4. Press the red ■ to stop. Press ✕ to close the controls.
5. Home → **Build Workflow** → add steps → Save → **Run** → ▶ on the controls → ■ to stop.
6. To see decline: Settings → Accessibility permission → **Decline**; automation can no longer start until consent is given again.

**Ads:** Free users see a labelled native ad card on Home and labelled banners on Workflows/Settings/About. There are no interstitial/full-screen ads. Never in the floating controls, over other apps, or while automation runs.

**Purchases:** `remove_ads_lifetime`, `pro_lifetime` (one-time). Pro unlocks unlimited workflows, section loops, double tap and import/export.

Video demonstration: <UNLISTED VIDEO LINK — owner to add>
