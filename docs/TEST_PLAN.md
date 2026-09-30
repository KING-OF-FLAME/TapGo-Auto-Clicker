# Test plan

## Automated (CI on every push: `.github/workflows/android-ci.yml`)
| Suite | Command | Covers |
|---|---|---|
| Core unit tests (JVM, virtual time) | `./gradlew :core:test` | Engine sequencing, pause/resume, stop/cancellation, loops & sections, min-gap timing, watchdog, repeated cancellations, service rejection, state transitions, validator bounds & invalid inputs, reorder/duplicate/toggle, JSON codec round-trip & malicious import rejection, draft restoration, entitlements (pending/refund/offline cache), feature gate, AdPolicy caps |
| App unit tests (Robolectric) | `./gradlew :app:testDebugUnitTest` | Room CRUD, free-tier limit, invalid saves, export/import, persistence across DB reopen (process restart) |
| Lint | `./gradlew :app:lintDebug` | Android lint (abortOnError) |
| Builds | `assembleDebug`, `bundleRelease` | R8/resource shrinking sanity |
| Metadata | `python3 scripts/check-store-metadata.py` | Listing lengths, forbidden claims |
| Secret scan | `scripts/check-no-secrets.sh` | Keystores, credentials, production ad IDs |

Instrumented (emulator job in CI, or locally with `./gradlew :app:connectedDebugAndroidTest`): disclosure rendering and Accept/Decline callbacks, plus `GestureEndToEndTest`, which enables the real accessibility service and verifies that taps land on a target button, a Scroll step scrolls a list, and Stop halts an endless run.

## Manual — physical device required
Accessibility gesture injection, overlays, billing and ads cannot be verified in CI. Run on at least one Pixel (stock) and one OEM device (Samsung/Xiaomi) per `DEVICE_TEST_MATRIX.md`.

### A. Onboarding & consent
| ID | Steps | Expected |
|---|---|---|
| A1 | Fresh install → launch | Splash briefly → Welcome; no ad, no consent form |
| A2 | Continue to disclosure → Decline | Home with "Setup needed"; Accessibility settings **not** opened |
| A3 | Settings → Accessibility permission → I agree | Help screen; "Open Accessibility settings" opens system settings |
| A4 | Enable TapGo gestures → return | Help shows "Automation ready" within a second |
| A5 | Quick Auto Click with consent declined | Routed to disclosure, not to Settings |
| A6 | Withdraw consent (Decline on disclosure) with service on | Any overlay closes; starting automation routes to disclosure |

### B. Engine & overlay
| ID | Steps | Expected |
|---|---|---|
| B1 | Quick → Show controls → app goes to background | Controls + one target; nothing running |
| B2 | Drag target, ▶ | Taps at target centre every interval (verify with a touch-visualiser app / Developer options → Show taps) |
| B3 | Pause, wait, resume | No taps while paused; resumes |
| B4 | ■ Stop during long wait | Stops instantly |
| B5 | Add swipe, run | Swipe follows arrow from start to end |
| B6 | Tap target to disable | Dimmed; skipped during run |
| B7 | Save from overlay (4th workflow on free) | Toast about the 3-workflow limit |
| B8 | Collapse while running | Only Stop + expand visible; Stop works |
| B9 | Rotate device with targets | Targets re-projected proportionally |
| B10 | Display size / font size changes | Targets stay proportional |
| B11 | Screen off during run | Run stops (setting on) |
| B12 | Disable service in Settings mid-run | Overlay disappears; run ends "service turned off" |
| B13 | Max run time 10 min, until-stopped workflow | Stops at 10 min |
| B14 | 1,000 start/stop cycles (monkey tap ▶/■) | No crash, no stuck overlay |
| B15 | Very long loop (10,000 × section) for 1 h | No ANR, memory flat |
| B16 | Kill app process from Settings → Force stop while running | Overlay gone; after re-enable nothing auto-runs |
| B17 | Low-memory (`adb shell am send-trim-memory <pkg> RUNNING_CRITICAL`) | No crash |

### C. Editor & persistence
| ID | Steps | Expected |
|---|---|---|
| C1 | New workflow, add each step type | Pro chips prompt paywall on free |
| C2 | Reorder / duplicate / toggle / delete | Timeline updates; validation card reflects issues |
| C3 | Place on screen for tap and swipe | App backgrounds, marker(s) shown, ✓ returns to editor with updated position |
| C4 | Rotate / "Don't keep activities" with unsaved edits | Draft restored |
| C5 | Save, force-stop, reopen | Workflow present |
| C6 | Export (Pro) → import file | Imported copies, not auto-run |
| C7 | Import malformed/huge file | Clear error, nothing saved |

### D. Billing — see `BILLING_SETUP.md` §6 (B1–B11).
### E. Ads
| ID | Steps | Expected |
|---|---|---|
| E1 | Debug build | Only Google test ads ("Test Ad" label) |
| E2 | EEA debug geography | Consent form appears after onboarding, not before |
| E3 | Run 3 workflows, return each time | First interstitial only after grace, then capped |
| E4 | Overlay visible or automation running, open TapGo | No banner, no interstitial |
| E5 | Buy Remove Ads | Banners vanish immediately |
| E6 | Airplane mode | App fully usable; no ad placeholders |

### F. Accessibility of TapGo's own UI
TalkBack walk-through of all screens (labels on icon buttons, switch states, headings), 200% font size, dark mode, 48 dp targets.
