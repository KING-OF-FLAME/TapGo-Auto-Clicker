# Device test matrix

Mark each cell ✅ / ❌ / n/a with build number and date. Minimum for release: one row from each of the first four groups.

| Device | Android | Skin | Onboarding A1–A6 | Engine B1–B8 | Rotation/density B9–B10 | Safety B11–B17 | Editor C1–C7 | Billing | Ads | TalkBack | Notes |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Pixel 8/9 | 16 / 17 | Stock | | | | | | | | | reference device |
| Pixel (emulator) | 8.0 (API 26) | AOSP | | | | | | n/a | test | | minSdk check |
| Samsung Galaxy A-series | 14–16 | One UI | | | | | | | | | "Installed apps" section in Accessibility |
| Xiaomi / Redmi / POCO | 13–15 | HyperOS/MIUI | | | | | | | | | autostart & battery saver may kill service |
| OnePlus / OPPO / realme | 14–16 | OxygenOS/ColorOS | | | | | | | | | background restrictions |
| Vivo | 13–15 | Funtouch/OriginOS | | | | | | | | | |
| Tablet / foldable | 14+ | any | | | | | | | | | layout + unfolded coordinates |
| Punch-hole / notch phone | any | any | | | | | | | | | cutout coordinate accuracy |
| Gesture nav vs 3-button nav | any | any | | | | | | | | | targets near nav bar |

## Overlay coordinate checks (Phase 4)
For each device: enable Developer options → Pointer location. Place targets at the four corners (≈5%), centre, and just under the status bar/cutout; run once; the pointer trace must match each marker centre within ~2 dp in portrait, landscape (both directions), after changing Display size, and with split-screen off.

## OEM notes
- **Xiaomi/HyperOS**: enable Autostart and set Battery saver → No restrictions, otherwise the service may be killed.
- **Samsung**: Settings → Apps → TapGo → Battery → Unrestricted.
- **Android 13+ sideloaded builds**: "Restricted setting" blocks enabling accessibility until App info → ⋮ → Allow restricted settings. Not applicable to Play installs.
- Some apps/games ignore injected gestures (e.g. secure windows, FLAG_SECURE, or anti-automation checks). Document, don't work around.
