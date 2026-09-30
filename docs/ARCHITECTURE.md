# Architecture

TapGo is a single-process, offline-first Android app split into two Gradle modules.

```
┌──────────────────────────── :app (Android) ─────────────────────────────┐
│  MainActivity ── Compose NavHost ── feature/* screens (+ EditorViewModel) │
│        │                    │                                             │
│        │           LocalAppContainer (manual DI, one per process)         │
│        │     ┌─────────────┬──────────────┬──────────────┬──────────────┐ │
│        │     │ Workflow    │ Settings     │ Billing      │ AdsManager   │ │
│        │     │ Repository  │ Repository   │ Repository   │ (UMP+AdMob)  │ │
│        │     │ (Room)      │ (DataStore)  │ (Play Billing)│  ↳ AdPolicy │ │
│        │     └─────────────┴──────────────┴──────────────┴──────────────┘ │
│        │                          AutomationBridge (in-process StateFlows)│
│        ▼                                   ▲                              │
│  TapGoAccessibilityService ── WorkflowEngine (core) ── AccessibilityGesture│
│        │                                               Dispatcher         │
│        └── OverlayController (TYPE_ACCESSIBILITY_OVERLAY views, no ads)   │
└───────────────────────────────────────────────────────────────────────────┘
┌──────────────────────────── :core (pure Kotlin/JVM) ─────────────────────┐
│ model/  Workflow, Step, Action (Tap, DoubleTap, Swipe, LongPress, Wait,   │
│         Loop), Repeat, NormalizedPoint, Limits, QuickSession, Editing      │
│ validation/ WorkflowValidator      engine/ ExecutionPlan, WorkflowEngine,  │
│ codec/  WorkflowCodec (versioned JSON)        GestureMapper, RunState      │
│ billing/ Entitlements, Resolver, Reconciler   gate/ FeatureGate           │
│ ads/    AdPolicy, AdConfig, InterstitialCounters                          │
└───────────────────────────────────────────────────────────────────────────┘
```

## Why a separate `:core` module
Everything that decides *what happens* — step validation, timing, loops, cancellation, free/Pro gating, entitlement resolution and ad frequency caps — is plain Kotlin with no Android dependency. It is covered by fast JVM unit tests (`./gradlew :core:test`) using virtual time (`kotlinx-coroutines-test`), so behaviour such as "stop cancels an endless run" or "never more than 20 gestures per second" is verified deterministically.

## Automation pipeline
1. The user configures steps (editor) or targets (Quick Auto Click).
2. The UI calls `rememberAutomationLauncher`, which enforces **disclosure accepted → service enabled → open session**.
3. `AutomationBridge.open(SessionRequest)` hands the request to the connected `TapGoAccessibilityService` (`OverlayHost`).
4. The service shows floating controls and markers. **Nothing runs until the user presses ▶.**
5. `WorkflowEngine` compiles steps into an `ExecutionPlan` (loops become nested sections, never expanded in memory), converts normalized points to pixels with `GestureMapper`, and awaits each `dispatchGesture` callback.
6. Engine `RunState` flows back through the bridge to the overlay, Home screen and ad policy.

### Safety mechanisms (all in `:core`, unit tested)
| Mechanism | Where |
|---|---|
| Hard bounds for every duration, count, loop and position | `Limits`, `WorkflowValidator` |
| ≥ 50 ms between gestures regardless of configuration | `WorkflowEngine` (`minGapBetweenGesturesMs`, cannot be lowered) |
| One run at a time | `WorkflowEngine.start` → `AlreadyRunning` |
| Watchdog / max run time (user setting, default 60 min) | `withTimeout` in engine |
| Stop after 5 consecutive system-cancelled gestures | engine |
| Immediate stop on service disconnect (`Rejected` dispatch) | engine + service teardown |
| Stop on screen off (setting, default on) | service `ACTION_SCREEN_OFF` receiver |
| Cancellation-safe coroutines; stop is idempotent | engine |

### Coordinates
Positions are stored as fractions (0–1) of the full display (`WindowManager.maximumWindowMetrics`, or `getRealSize` before API 30). Overlay windows use `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, cutout mode `ALWAYS` (API 30+; `SHORT_EDGES` on 28–29) and `fitInsetsTypes = 0`, so window coordinates equal screen coordinates. On rotation or display-size change, markers are re-projected from their normalized positions.

### Overlay
Views are plain Android `View`s (no Compose in the service) added with `TYPE_ACCESSIBILITY_OVERLAY`, which requires no `SYSTEM_ALERT_WINDOW` permission. Markers become `FLAG_NOT_TOUCHABLE` while running so injected taps pass through to the app underneath. The overlay has no ad code path, and `AdPolicy` also refuses `AdSurface.Overlay`.

### Process death / crash
Overlay windows belong to the process and disappear with it. When Android reconnects the service, it starts idle; runs are never resumed automatically. The editor mirrors its draft into `SavedStateHandle` as JSON so unsaved edits survive process death.

## Persistence
* **Room** (`tapgo.db`, schema exported to `app/schemas`): one `workflows` table. Steps and repeat are stored as versioned JSON (`schema_version` column) produced by `WorkflowCodec`, so the step model can evolve without table migrations. No destructive migration fallback is configured.
* **DataStore Preferences**: theme, dynamic colour, onboarding/consent flags, Quick settings, safety limits, cached entitlements, interstitial counters.
* Backup and device-transfer are disabled (`allowBackup=false`, `data_extraction_rules.xml` excludes everything) so "workflows stay on this device" holds.

## Monetization
* `BillingRepository` connects with exponential-backoff reconnection, queries `remove_ads_lifetime` and `pro_lifetime` (localized prices from Play), acknowledges purchases, and reconciles through `EntitlementReconciler` (Play authoritative; cache used offline).
* `AdsManager` requests UMP consent only after onboarding and only for users without an ad-free entitlement, initializes the Mobile Ads SDK only when `canRequestAds()` is true, and asks `AdPolicy` before every banner/interstitial.

## Dependency injection
A small manual container (`AppContainer`) created in `TapGoApplication`; exposed to Compose through `LocalAppContainer` and to the service through the `Application`. No reflection-based DI framework is needed at this size.
