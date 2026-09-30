# TapGo - Auto Clicker

Offline-first Android auto clicker and visual gesture workflow builder with tap, swipe, hold, loops, local profiles, optional ads, and one-time Pro unlock.

TapGo performs **only** the deterministic tap / double-tap / swipe / hold / wait / loop steps a user configures and explicitly starts. It has no backend, no account, no cloud sync, no analytics SDK, and no autonomous screen interpretation.

| | |
|---|---|
| Application ID | `io.github.kingofflame.tapgo` (permanent after first Play upload) |
| Min / target / compile SDK | 26 / 36 / 37 |
| Stack | Kotlin 2.4, Jetpack Compose + Material 3, Coroutines/Flow, Room, DataStore, AccessibilityService `dispatchGesture` |
| Monetization | AdMob (free tier) + Play Billing one-time products `remove_ads_lifetime`, `pro_lifetime` |

## Features

**Free**: Quick Auto Click floating controls, single and multi-point taps, swipes, holds, waits, tap/swipe chains, whole-workflow repeat (N rounds or until stopped), up to 3 saved workflows.

**Pro Lifetime**: unlimited workflows, section loops, double tap, JSON import/export, no ads.
**Remove Ads Lifetime**: all free features, no ads.

Safety: minimum 50 ms between gestures, bounded durations, a max-run-time watchdog (default 60 min), stop when the screen turns off, auto-stop after 5 consecutive system-cancelled gestures, and an always-visible red Stop button.

## Repository layout

```
core/     Pure Kotlin/JVM: model, validator, engine, JSON codec, entitlements, feature gate, AdPolicy (+ unit tests)
app/      Android app: Compose UI, AccessibilityService + overlay, Room/DataStore, Billing, Ads
docs/     Architecture, policy, privacy, Play Console, release and QA documentation
site/     Static landing page + privacy policy for GitHub Pages
branding/ Icon / feature-graphic sources and exports, screenshot templates
fastlane/ Store metadata and lanes for later automated releases
scripts/  CI helpers (secret scan)
```

## Build

Requirements: JDK 17+ (21 recommended), Android SDK with platform 37.

```bash
./gradlew :core:test                 # engine/validator/codec/billing/ads-policy unit tests
./gradlew :app:testDebugUnitTest     # Robolectric Room/repository tests
./gradlew :app:lintDebug
./gradlew :app:assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:bundleRelease         # app/build/outputs/bundle/release/app-release.aab
```

Debug builds always use Google's public **test** ad IDs and the `.debug` application ID suffix. Release signing and production AdMob IDs come from an untracked `keystore.properties` or environment variables — see [`docs/RELEASE_GUIDE.md`](docs/RELEASE_GUIDE.md) and [`keystore.properties.example`](keystore.properties.example).

## Install a test APK on your phone
Open **GitHub → Releases** on your Android phone, download `TapGo-<tag>-test.apk`, allow your browser to install unknown apps, and install. New test APKs are published by pushing a `v*` tag or running **Actions → Release APK / AAB**. See `docs/ADS_QUICKSTART.md` to add real AdMob IDs and signing secrets for a store build.

## Documentation

- [Architecture](docs/ARCHITECTURE.md) · [Permissions](docs/PERMISSIONS.md) · [Play policy baseline](docs/PLAY_POLICY_BASELINE.md)
- [Privacy policy](docs/PRIVACY_POLICY.md) · [Data safety draft](docs/DATA_SAFETY_DRAFT.md) · [Accessibility declaration](docs/ACCESSIBILITY_DECLARATION_DRAFT.md) · [Ads declaration](docs/ADS_DECLARATION_DRAFT.md)
- [Monetization](docs/MONETIZATION.md) · [Billing setup](docs/BILLING_SETUP.md) · [AdMob setup](docs/ADMOB_SETUP.md) · [Ads quick start](docs/ADS_QUICKSTART.md)
- [Test plan](docs/TEST_PLAN.md) · [Device matrix](docs/DEVICE_TEST_MATRIX.md) · [Reviewer notes](docs/REVIEWER_NOTES.md) · [Review video script](docs/ACCESSIBILITY_REVIEW_VIDEO_SCRIPT.md)
- [Store listing](docs/PLAY_STORE_LISTING.md) · [ASO keywords](docs/ASO_KEYWORDS.md) · [Store asset brief](docs/STORE_ASSET_BRIEF.md)
- [Release guide](docs/RELEASE_GUIDE.md) · [Fastlane](docs/FASTLANE_SETUP.md) · [Play Console checklist](docs/PLAY_CONSOLE_CHECKLIST.md) · [Launch runbook](docs/PLAY_CONSOLE_LAUNCH_RUNBOOK.md) · [Post-launch](docs/POST_LAUNCH.md)
- [Progress log](docs/PROGRESS.md) · [Changelog](CHANGELOG.md)

## License

Proprietary — see [LICENSE](LICENSE).
