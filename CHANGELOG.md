# Changelog

All notable changes to TapGo. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), versions follow SemVer.

## [1.0.1] - 2026-10-02
### Changed
- Privacy policy link now opens the public policy page; real support email in About.
- Removed the About "Website & FAQ" link, which pointed to a page that does not exist.

## [1.0.0] - 2026-10-02 (internal testing)
### Added
- Scroll step (up/down/left/right, distance, speed, placeable scroll area).
- Speed button in the Quick Auto Click floating controls (50 ms – 5 s presets, remembered).
- In-app guide for Android 13+ "App was denied access" (restricted settings) on APK installs, with an "Open App info" shortcut.
- Emulator end-to-end CI test that enables the real accessibility service and verifies taps, scrolls and Stop.
### Changed
- Run mode: tap the move (✥) button on the floating controls to drag workflow markers, then ✓ to save the new positions to the workflow (also reflected in the editor). Markers show their step numbers; scroll markers move as a pair.
- Markers are made pass-through before a run starts so the first tap never lands on TapGo's own marker.
- New steps start at spread-out positions instead of all in the screen centre.
- Steps are turned on/off from the step menu; off steps show a clear "OFF" badge and a "Turn all on" banner (replaces the easy-to-miss per-step switch).
- Quick Auto Click floating controls with draggable tap targets and swipe targets, enable/disable per target, save as workflow.
- Visual workflow builder: tap, swipe, hold, wait; Pro double tap and section loops; reorder, duplicate, toggle, place on screen, preview with cycle-time estimate.
- Deterministic engine with pause/resume/stop, max-run watchdog, stop on screen off, minimum 50 ms gesture spacing, auto-stop on repeated system cancellations.
- Prominent Accessibility disclosure with accept/decline, re-openable from Settings; Help & permissions status screen.
- Local persistence (Room + DataStore), versioned JSON import/export (Pro).
- Google Play Billing one-time products: Remove Ads Lifetime, Pro Lifetime; offline entitlement cache.
- AdMob native card (Home) and banners (Workflows, Settings, About) behind UMP consent, suppressed for ad-free users, during automation and in overlays. No interstitial ads.
- Light/dark themes, dynamic colour option, splash screen, edge-to-edge.
- Documentation for privacy, Data safety, Accessibility declaration, release, QA and Play Console launch.
