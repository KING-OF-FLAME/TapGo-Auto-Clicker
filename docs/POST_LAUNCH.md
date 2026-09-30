# Post-launch quality & ASO plan

No invasive tracking: TapGo ships no analytics SDK. Use Play Console's built-in, aggregated data.

## Android vitals
- Weekly: Quality → Android vitals → crash rate, user-perceived ANR rate, excessive wakeups, slow start. Keep below bad-behaviour thresholds (crash 1.09%, ANR 0.47%) and ideally < 0.5% / < 0.2%.
- Crashes & ANRs: read clusters, deobfuscate with the uploaded `mapping.txt`, add a regression unit test to `:core` where possible.
- Pre-launch report after each upload: fix crashes and accessibility warnings.
- Optional later (requires privacy review and policy/Data safety update): opt-in crash reporting. Not in V1.

## Review responses (templates — never incentivise or ask only for positive reviews)
- **Bug report**: "Thanks for reporting this. Could you email support (Settings → About) with your phone model and Android version? We'll look into it and reply there."
- **Service turns off**: "Some phones stop background services to save battery. Please set TapGo's battery usage to Unrestricted (Settings → Apps → TapGo → Battery). Help & permissions in the app has device-specific tips."
- **Doesn't work in a specific app/game**: "Some apps block automated gestures. TapGo only performs standard Android gestures and cannot bypass an app's restrictions. Please also respect that app's terms."
- **Price / ads feedback**: "Thanks for the feedback. TapGo's core features stay free; Remove Ads and Pro are one-time purchases with no subscription."
- **Positive**: "Thank you! If you have ideas for the workflow builder, we'd love to hear them via Settings → About."

## ASO experiment backlog (Store listing experiments, one variable at a time, ≥ 7 days, 50/50)
1. Short description: control vs "Tap, swipe and hold on repeat — build workflows that stay on your device."
2. Feature graphic: dark ink vs flame gradient background.
3. Screenshot 1: Quick Auto Click controls vs editor timeline.
4. Icon: current ring vs ring with "go" arrow (must remain recognisable).
5. Localised listing (hi-IN) impact on India conversion.

## Screenshot experiment ideas
Captions emphasising control ("Pause or stop instantly") vs speed ("Auto tap in seconds"); showing dark vs light theme; including the privacy screen vs not.

## Localization backlog
hi-IN (listing + UI) → es-419 → pt-BR → id-ID → vi-VN → tr-TR. Precondition: move remaining hard-coded Compose strings into `strings.xml`.

## Pricing experiments
Use Play Console price experiments (one-time products) per country after ≥ 1,000 paywall views/month: e.g. India Pro ₹149 vs ₹199; Remove Ads ₹49 vs ₹79. Never show fake discounts or countdowns.

## Ad-frequency experiments (usability first)
Change one `AdConfig` constant per release and compare retention (Console → Statistics → Retained installers / uninstall rate) and ad revenue: e.g. banner removed from Settings, or native card moved lower on Home (TapGo deliberately has no interstitials). Rollback if day-7 retention drops.

## Privacy-respecting funnel metrics (Play Console only)
Store listing visitors → installs (conversion), installs → uninstalls, in-app product purchases (Monetize → Financial reports), rating trend, vitals. In-app, only local counters that never leave the device.

## Cadence
- Patch releases (x.y.Z) for crashes within 72 h of detection.
- Minor releases monthly (features, localization).
- Keep `CHANGELOG.md` and fastlane changelogs in sync; staged rollout for every production release.
- Re-audit `PLAY_POLICY_BASELINE.md` every 6 months and before each targetSdk bump (next: API 37 expected Aug 2027).
