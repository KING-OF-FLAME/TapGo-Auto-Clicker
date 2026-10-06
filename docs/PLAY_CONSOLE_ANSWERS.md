# TapGo: Play Console answers (copy and paste)

Go to **Play Console → your app → Policy and programs → App content**, and fill the items below in this order.

## 1. Privacy policy
`https://gist.github.com/KING-OF-FLAME/8a38385681d4d40c8d09f9a4b6ce6239`

## 2. App access
Choose **All functionality is available without special access**. If you are asked for instructions, paste:

> No login is required. Open TapGo, tap Get started, read the Accessibility permission screen and tap "I agree, continue", then enable "TapGo gestures" in Android Accessibility settings. Home, Quick Auto Click, Show floating controls, drag target 1 over any item, press the play button. Press the red stop button to stop.

## 3. Ads
**Does your app contain ads?** Yes.

## 4. Content rating
- Email: `mr.yashraj5233@gmail.com`
- Category: **Utility, Productivity, Communication, or Other**
- Violence, sexual content, language, controlled substances, gambling: all **No**
- Users can interact or exchange content: **No**
- Shares user location: **No**
- Digital purchases: **Yes**
- Expected result: Everyone / PEGI 3 / IARC 3+

## 5. Target audience
Age group: **18 and over** only. Not appealing to children.

## 6. Other declarations (all No / None)
News app: No. COVID-19 contact tracing and status: No. Government app: No. Financial features: None. Health: None.

## 7. Advertising ID
**Yes.** Purposes: Advertising or marketing; Analytics; Fraud prevention, security and compliance.

## 8. Data safety
- Does your app collect or share required user data types? **Yes**
- Is all data encrypted in transit? **Yes**
- Can users request data deletion? Say **No** for developer-held data. TapGo has no servers. If asked, write: "TapGo stores no data on its own servers. Uninstalling deletes all app data."

Data types to tick (all are collected and shared with Google through the ads SDK, not ephemeral, **required** for free users):

| Category | Type | Purposes |
|---|---|---|
| Location | Approximate location | Advertising or marketing; Analytics; Fraud prevention |
| App activity | App interactions | Advertising or marketing; Analytics |
| App info and performance | Diagnostics | Analytics; Fraud prevention |
| App info and performance | Other app performance data | Analytics |
| Device or other IDs | Device or other IDs | Advertising or marketing; Analytics; Fraud prevention |

And one that is collected but **not shared**, **optional**: Financial info, Purchase history, purpose App functionality.

Do not tick anything else. Security practices: encrypted in transit Yes, independent security review No, Families policy No.

## 9. Accessibility API declaration
**Is your app an accessibility tool?** No.

**Core functionality that needs the API:**
> TapGo is an auto clicker and gesture workflow builder. Its core feature is to perform touch gestures (taps, double taps, swipes, scrolls and holds, separated by waits and optional repeats) at screen positions and with timings that the user configures, and only after the user presses Play. The AccessibilityService API is required because AccessibilityService.dispatchGesture() is the only public Android API that lets an app perform touch gestures on behalf of the user. The same service displays TapGo's floating Play/Pause/Stop controls using TYPE_ACCESSIBILITY_OVERLAY.

**Data accessed, how it is used, and whether it is shared:**
> The service is configured with canPerformGestures=true and canRetrieveWindowContent=false, requests no accessibility event types and does not filter key events. It cannot read screen content, text, or which app is in the foreground. TapGo reads only the display size, to convert the user's saved positions into screen coordinates. No personal or sensitive data is collected, stored off-device, or shared through the Accessibility API. The service never acts on its own: it runs only the steps the user created, and stops immediately when the user presses Stop, turns the screen off (default), disables the service, or a safety limit is reached.

**Prominent disclosure:** shown in onboarding page 3 and in Settings → Accessibility permission, before Android's Accessibility settings are opened. The user must tap "I agree, continue" and can tap "Decline".

**Video link:** you need to record a 1–2 minute screen video and upload it as an unlisted YouTube link. Steps are in `docs/ACCESSIBILITY_REVIEW_VIDEO_SCRIPT.md`. Install the **test APK** to record it (Google test ads, so no risk to AdMob).

## 10. Store listing (Grow users, Store presence, Main store listing)
- App name: `TapGo - Auto Clicker`
- Short description: `Auto tap and swipe with visual workflows. Private, offline, you stay in control.`
- Full description: copy it from `docs/PLAY_STORE_LISTING.md` (the block under "Full description")
- App icon: `branding/export/play-icon-512.png`
- Feature graphic: `branding/export/feature-graphic-1024x500.png`
- Phone screenshots (up to 8): `fastlane/metadata/android/en-US/images/phoneScreenshots/1.png` to `8.png` (real 1080x1920 captures; raw set in `store/screenshots/phone/`)
- Category: **Tools**
- Contact email: `mr.yashraj5233@gmail.com`
- Website: leave empty
