# Store asset brief

Brand tokens: Flame `#FF5A36`, Ember `#FF8A3D`, Spark `#FFC857`, Lagoon `#2EC4B6`, Violet `#7C5CFF`, Ink `#14121A`, Paper `#FBF7F4`. Typeface: system sans (Roboto on Pixel), weights 800–900 for headlines. Motif: tap ring + touch point + "go" sparks.

## Deliverables
| Asset | Spec | Source | Export |
|---|---|---|---|
| Adaptive launcher icon | 108 dp foreground/background layers, 66 dp safe zone | `app/src/main/res/drawable/ic_launcher_{foreground,background}.xml` | built into APK |
| Monochrome icon (themed icons, Android 13+) | single colour layer | `ic_launcher_monochrome.xml` | built into APK |
| Play icon | 512×512 PNG, 32-bit, ≤ 1 MB, no transparency required | `branding/icon-master.svg` | `branding/export/play-icon-512.png` |
| Feature graphic | 1024×500 PNG/JPEG, no transparency | `branding/feature-graphic.svg` | `branding/export/feature-graphic-1024x500.png` |
| Phone screenshots | 6 × portrait, 1080×1920 (9:16) or device native ≤ 3840 px, PNG/JPEG | `branding/screenshot-template.html` | `branding/export/screenshot-N.png` |
| Preview video (optional) | YouTube, 30–60 s, no ads in video | storyboard below | — |

Regenerate PNG exports: `node branding/render.mjs` (uses the pre-installed Playwright/Chromium) or open the SVGs in any vector editor.

## Ready-made store screenshots (V1)
Phone screenshots are built from real captures of the app. `.github/workflows/store-screenshots.yml`
(test: `app/src/androidTest/.../e2e/StoreScreenshotsTest.kt`) captures nine 1080×1920 screens on an
emulator into `store/screenshots/phone/`. `node branding/store/render.mjs` then places eight of them in
a phone frame with a headline (`branding/store/frame1–8.html`) and writes the listing images to
`store/screenshots/listing/` and `fastlane/metadata/android/en-US/images/phoneScreenshots/1–8.png`
(Home, multi-point run, Watch Me, recording review, chain, scheduled start, run history, plans).
Everything inside the phone is the real app; the overlay shots run real gestures on a debug-only
screen titled "Sample app". After a UI change: re-run the workflow, pull, then re-render.

| # | Headline | Shows |
|---|---|---|
| 1 | Auto tap in seconds | Floating controls running with tap targets 1–2 and a swipe target over a neutral app |
| 2 | Build tap + swipe workflows | Workflow editor timeline |
| 3 | One app. Every tap. | Home: Quick Auto Click + Build Workflow + recent workflows |
| 4 | Pause or stop instantly | Controls + running card with Stop, safety settings |
| 5 | Private by design | Privacy screen |

## Screenshot story (captions are truthful to the V1 build)
| # | Caption | Capture (real app, release build, light theme unless noted) |
|---|---|---|
| 1 | **Auto tap in seconds** | Floating controls + target "1" over a neutral app (e.g. a calculator or the Settings list); status "Running" |
| 2 | **Build tap + swipe workflows** | Editor timeline with Tap, Wait, Swipe, Hold steps |
| 3 | **Place, reorder and tune every action** | Step sheet open with position sliders and "Place on screen" |
| 4 | **Save reusable on-device workflows** | Workflows tab with 3 workflows (free counter visible or Pro) |
| 5 | **Pause or stop instantly** | Overlay collapsed/expanded with red Stop visible, Home "Automation running" card |
| 6 | **Private by design — workflows stay on device** | Privacy screen "The short version" (dark theme) |

(Caption 3 was adjusted from "Drag, reorder…" because steps are reordered with menu actions, not drag-and-drop, in V1; targets on screen *are* draggable.)

## Capture instructions
1. Release build from internal testing, Pro test account (so no ads appear in screenshots) — or disable ads by buying Remove Ads with a license tester.
2. Device: Pixel, 1080×2400, Display size default, English (US), 100% font.
3. Enable Demo mode for a clean status bar: `adb shell settings put global sysui_demo_allowed 1` then `adb shell am broadcast -a com.android.systemui.demo -e command enter`, set clock `-e command clock -e hhmm 0930`, battery full, notifications hidden.
4. `adb exec-out screencap -p > raw-N.png`.
5. Drop into `branding/screenshot-template.html` (change `data-shot` and caption), render with `node branding/render.mjs --screens` → `branding/export/screenshot-N.png`.
6. Never show third-party app logos, game UI or copyrighted content prominently; use system apps or a blank test app for backgrounds.

## Export checklist
- [ ] Icon 512×512, no alpha issues, matches launcher icon
- [ ] Feature graphic 1024×500, key text inside central safe area (avoid outer 10%)
- [ ] 6 screenshots, same aspect ratio, captions ≤ 6 words, no prices/"best"/"#1"
- [ ] All screenshots from the current version
- [ ] Files named for fastlane: `fastlane/metadata/android/en-US/images/{icon.png,featureGraphic.png,phoneScreenshots/1.png…}`

## Preview video storyboard (optional, 30 s)
0–4 s logo ring pulse → 4–10 s Quick Auto Click: drag target, ▶, taps visible → 10–18 s editor: add swipe, reorder, save → 18–24 s run workflow, ■ stop → 24–30 s "Private by design · No account" end card. No ads, no third-party games.
