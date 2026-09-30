# AdMob & consent setup

SDKs: `play-services-ads` 25.5.0, `user-messaging-platform` 4.0.0. Code: `app/.../ads/AdsManager.kt`, `BannerAd.kt`; policy: `core/.../ads/AdPolicy.kt`.

## 1. Create the AdMob app and units
1. https://admob.google.com → Apps → Add app → Android → "Is the app listed on a supported app store?" → No (until published) → name **TapGo**.
2. Create ad units: **Banner** (`TapGo banner`) and **Interstitial** (`TapGo interstitial`). Suggested interstitial frequency cap in AdMob: 1 per 10 minutes (the app already caps locally).
3. After the app is live, link it to the Play listing in AdMob (App settings → App store details).
4. Create **app-ads.txt**: host at the root of your developer website domain (the website set in Play Console). If you use GitHub Pages, the file must be at the domain root (a user/org page such as `https://king-of-flame.github.io/app-ads.txt`), not a project sub-path.

## 2. Inject IDs
Owner IDs live in `app/admob.properties` (Banner + Native Advanced configured; interstitial optional). The sources below override that file:
Release builds read, in order, `keystore.properties` or environment variables:
```
admobAppId=ca-app-pub-…~…            (TAPGO_ADMOB_APP_ID)
admobBannerId=ca-app-pub-…/…         (TAPGO_ADMOB_BANNER_ID)
admobInterstitialId=ca-app-pub-…/…   (TAPGO_ADMOB_INTERSTITIAL_ID)
```
- **Debug builds always use Google's public test IDs** (hard-coded in `app/build.gradle.kts`), so a debug build cannot serve live ads.
- If production IDs are missing, a release build falls back to test IDs, logs a warning, and About shows "Ads: Google test mode". For the store build run `./gradlew bundleRelease -Ptapgo.requireProductionConfig=true`, which **fails** if IDs or the signing key are missing.
- `scripts/check-no-secrets.sh` (CI) fails if a non-test `ca-app-pub-` ID is committed.
- Also add your own devices as test devices in AdMob → Settings → Test devices before tapping live ads.

## 3. Consent (UMP)
1. AdMob → **Privacy & messaging** → create a **European regulations (GDPR)** message (IAB TCF) and, if you serve US users, a **US states regulations** message. Add the privacy policy URL. Publish.
2. The app calls `requestConsentInfoUpdate` + `loadAndShowConsentFormIfRequired` on resume **after onboarding** and only for users without an ad-free purchase; the SDK is initialized only when `canRequestAds()` is true.
3. When required, **Settings → Ad privacy choices** opens `showPrivacyOptionsForm`.
4. Testing EEA consent: temporarily add `ConsentDebugSettings` with `DebugGeography.DEBUG_GEOGRAPHY_EEA` and your hashed device ID in a local debug-only change (do not commit).

## 4. Data safety / declarations impact
- Contains ads: **Yes**. Advertising ID: **Yes** (AD_ID merged by the SDK).
- Data safety: device IDs, approximate location, app interactions, diagnostics — collected & shared (see `DATA_SAFETY_DRAFT.md`).
- Families: not enrolled; audience 18+.

## 5. Placement rules (enforced by `AdPolicy`)
Native card on Home ("Ad" badge + AdChoices); banners on Workflows, Settings, About, labelled "Advertisement". Interstitial: only when returning to the app after a finished run, after a 3-run grace period, ≥ 3 runs and ≥ 10 min apart, ≤ 3/day. Never: overlay, over other apps, while automation or floating controls are active, onboarding, disclosure, help, editor, Quick setup, paywall.

## 6. "Contains ads" reminder
Play Console → App content → **Ads** → "Yes, my app contains ads". Missing this is a common rejection reason.
