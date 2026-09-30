# Progress

| Phase | Scope | Status | Verified by |
|---|---|---|---|
| 0 | Bootstrap, policy audit, Gradle catalog, CI, shell | ✅ | CI build; `PLAY_POLICY_BASELINE.md` |
| 1 | Design system, navigation, all screens, previews | ✅ | CI compile + lint; previews in `feature/*` |
| 2 | Accessibility onboarding, disclosure, service, status | ✅ | CI; instrumented `DisclosureContentTest`; physical test list in `TEST_PLAN.md` A |
| 3 | Deterministic gesture engine | ✅ | 19 engine unit tests (`:core`) |
| 4 | Floating overlay & target placement | ✅ code / ⏳ device | Needs physical matrix `DEVICE_TEST_MATRIX.md` |
| 5 | Visual workflow builder | ✅ | Editing/validation/restoration unit tests |
| 6 | Room + DataStore + import/export | ✅ | Robolectric repository tests, codec tests |
| 7 | Play Billing + paywall | ✅ code / ⏳ Console | Entitlement tests; `BILLING_SETUP.md` matrix |
| 8 | AdMob + UMP + caps | ✅ code / ⏳ AdMob account | AdPolicy tests |
| 9 | Reliability, QA docs | ✅ docs / ⏳ device | `TEST_PLAN.md`, `DEVICE_TEST_MATRIX.md`, `REVIEWER_NOTES.md` |
| 10 | Branding, store assets, ASO, site | ✅ | `branding/`, `site/`, metadata check script |
| 11 | Privacy, Data safety, declarations | ✅ drafts | `docs/*_DRAFT.md`, video script |
| 12 | Release build, signing, CI/CD, fastlane | ✅ | CI `bundleRelease`; `RELEASE_GUIDE.md` |
| 13 | Play Console handoff | ✅ | `PLAY_CONSOLE_LAUNCH_RUNBOOK.md` |
| 14 | Post-launch plan | ✅ | `POST_LAUNCH.md` |

## Verification log
- 2026-09-30: `:core:test` 65/65 passing locally (JDK 21, Gradle 9.7.1) and in CI.
- 2026-09-30: CI run #2 (ubuntu-latest, commit bdba02f): secret scan, metadata check, `:core:test`, `:app:testDebugUnitTest` (Robolectric), `:app:lintDebug`, `:app:assembleDebug`, `:app:bundleRelease` (R8 + resource shrinking) — all green.

## Deviations from the master plan (and why)
- **No SYSTEM_ALERT_WINDOW**: floating controls use `TYPE_ACCESSIBILITY_OVERLAY` owned by the service → one sensitive permission instead of two. Overlay "permission education" is replaced by an explanation in Help & permissions.
- **Package ID** `io.github.kingofflame.tapgo` (a namespace derived from the GitHub account) instead of the `com.yourpublisher.*` placeholder. Change it *before* the first Play upload if you own a domain you prefer.
- **Repository name** is `TapGo-Auto-Clicker` (existing repo); Gradle root project is named `tapgo-android`.
- **Step reordering** uses Move up/down menu actions (accessible) rather than drag-and-drop; screenshot caption 3 adjusted accordingly.
- **Local Android build**: the authoring container had no access to Google Maven, so Android compilation/lint ran in GitHub Actions.

## Still requires a physical device / owner action
Gesture accuracy across OEMs, overlay behaviour, real billing with license testers, AdMob consent & live ads, TalkBack pass, review video recording, Play Console setup, support email, keystore generation.
