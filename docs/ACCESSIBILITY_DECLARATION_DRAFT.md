# Play Console — AccessibilityService API declaration (draft)

Path: Play Console → App content → **Sensitive app permissions / Accessibility API** (wording may vary).

## Is your app an accessibility tool? — **No**
TapGo is a user-directed gesture automation utility. It does **not** set `android:isAccessibilityTool="true"`.

## Core functionality that requires the API
> TapGo is an auto clicker and gesture workflow builder. Its core feature is to perform touch gestures — taps, double taps, swipes and holds, separated by waits and optional repeats — at screen positions and with timings that the user configures, and only after the user presses Play. The AccessibilityService API is required because `AccessibilityService.dispatchGesture()` is the only public Android API that lets an app perform touch gestures on behalf of the user. The same service displays TapGo's floating Play/Pause/Stop controls using `TYPE_ACCESSIBILITY_OVERLAY`.

## Data accessed, how it is used, and whether it is shared
> The service is configured with `canPerformGestures="true"` and `canRetrieveWindowContent="false"`, requests no accessibility event types and does not filter key events. It therefore cannot read screen content, text, or which app is in the foreground. TapGo reads only the display size, to convert the user's saved positions into screen coordinates. No personal or sensitive data is collected, stored off-device, or shared through the Accessibility API. The service never acts autonomously: it executes only the deterministic steps the user created, never interprets the screen, and stops immediately when the user presses Stop, turns the screen off (default setting), disables the service, or a safety limit is reached.

## Prominent disclosure (in-app)
Shown in onboarding (page 3) and re-openable from **Settings → Accessibility permission**. It is displayed **before** TapGo opens Android's Accessibility settings, requires tapping **"I agree, continue"**, and offers **"Decline"**. Text source: `app/src/main/java/io/github/kingofflame/tapgo/feature/onboarding/DisclosureContent.kt`.

Current text:
- Title: *Accessibility permission*
- Intro: *TapGo needs Android's Accessibility Service permission to perform the taps, swipes and holds that you set up. Please read how it is used before you continue.*
- Why TapGo needs it: perform only the tap, double-tap, swipe, hold and wait steps you create and start yourself; show TapGo's floating controls and target markers over other apps.
- What it can access: the ability to perform touch gestures at positions you choose; your screen size.
- What TapGo never does: does not read, record or collect screen content or typing; never decides by itself what to press; no data obtained through this permission is collected, stored off-device or shared; automation never starts on its own (only on Play or a schedule the user set). Watch Me records only the positions the user touches on TapGo's own layer while recording, to repeat them; kept on-device.
- You stay in control: Stop button; decline and still browse/build; review anytime in Settings.

## Consistency checklist
- [x] Manifest service + `accessibility_service_config.xml` capabilities match the text above.
- [x] `accessibility_service_description` string (shown by Android) matches.
- [x] Privacy policy §2 matches.
- [x] Store listing mentions the permission and its purpose.
- [ ] Review video recorded per `ACCESSIBILITY_REVIEW_VIDEO_SCRIPT.md` and uploaded (unlisted YouTube / Drive link) — **owner action**.

## Reviewer video shot list (short form)
1. Launch app (fresh install) → onboarding → disclosure screen fully scrolled.
2. Tap **Decline** → app usable; Home shows "Setup needed"; no settings opened.
3. Settings → Accessibility permission → **I agree, continue** → Help screen → Open Accessibility settings → enable *TapGo gestures* → confirm system dialog.
4. Back in TapGo → create a workflow (tap + wait + swipe) in the editor → Run → floating controls appear → press ▶ in a demo app → gestures visibly execute.
5. Press ■ Stop → run stops instantly. Close controls.
6. Show Settings → Accessibility permission → Decline (withdraw) and switching the service off.

Full script: `ACCESSIBILITY_REVIEW_VIDEO_SCRIPT.md`.
