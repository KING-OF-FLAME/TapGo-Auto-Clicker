# Ads quick start — how to add your AdMob details

> **Current status:** the owner's IDs are configured in `app/admob.properties` — App ID, Banner (`TapGo_Banner_Main`) and Native Advanced (`TapGo_Home_Native_advanced`). No interstitial unit exists yet, so release builds show **no interstitials**; create an Interstitial unit and put its ID in `admobInterstitialId=` to enable them. Debug/test APKs always use Google test ads.

Short, step-by-step version of `ADMOB_SETUP.md`. You need: a Google account, and (for step 6) the upload keystore from `RELEASE_GUIDE.md`.

> **Never paste real ad IDs into the code or commit them.** Debug/test APKs always show Google *test* ads — that is expected. Real ads only appear in the signed release build.

## 1. Create the AdMob account
1. Go to https://admob.google.com and sign in → accept terms → fill in country, time zone and payment currency.
2. Add payment/tax details later under **Payments** (needed only to get paid).

## 2. Add the app in AdMob
1. **Apps → Add app → Android**.
2. "Is the app listed on a supported app store?" → **No** (choose Yes after your Play listing is live and link it).
3. App name: **TapGo**. Keep user metrics on (optional) → **Add app**.
4. Copy the **App ID** — looks like `ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY` (note the `~`).

## 3. Create two ad units
1. In the TapGo app page → **Ad units → Add ad unit → Banner** → name `TapGo banner` → Create → copy the ID (`ca-app-pub-…/…`, note the `/`).
2. **Add ad unit → Interstitial** → name `TapGo interstitial` → (optional) Advanced settings → frequency cap *1 impression per 10 minutes* → Create → copy the ID.

You now have 3 values:
| Name | Example format | Used for |
|---|---|---|
| App ID | `ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY` | Manifest (SDK init) |
| Banner ID | `ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ` | Home / Workflows / Settings / About banners |
| Interstitial ID | `ca-app-pub-XXXXXXXXXXXXXXXX/WWWWWWWWWW` | Occasional full-screen ad after a finished run |

## 4. Consent message (required for EU/UK users)
AdMob → **Privacy & messaging** → **European regulations** → Create message → select TapGo → add your privacy policy URL `https://king-of-flame.github.io/TapGo-Auto-Clicker/privacy.html` → Publish. (Optional: **US state regulations** message too.) The app already shows it automatically when needed.

## 5. Where the IDs go
Edit `app/admob.properties` (tracked; AdMob IDs are not secrets — they are visible inside every APK). `keystore.properties` or `TAPGO_ADMOB_*` environment variables/GitHub secrets override it if you prefer not to commit them. Keys: `admobAppId`, `admobBannerId`, `admobNativeId`, `admobInterstitialId` (optional).

## 5a. Signing on your computer
Create a file named `keystore.properties` in the project root (it is git-ignored) — copy `keystore.properties.example` and fill in:
```
admobAppId=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
admobBannerId=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
admobInterstitialId=ca-app-pub-XXXXXXXXXXXXXXXX/WWWWWWWWWW
storeFile=../tapgo-upload.jks
storePassword=…
keyAlias=tapgo-upload
keyPassword=…
```
Then: `./gradlew :app:bundleRelease -Ptapgo.requireProductionConfig=true` → upload `app/build/outputs/bundle/release/app-release.aab` to Play Console.

## 5b. Signing on GitHub (no Android Studio needed)
GitHub repo → **Settings → Secrets and variables → Actions → New repository secret**, add:

| Secret name | Value |
|---|---|
| `TAPGO_ADMOB_APP_ID` | your App ID |
| `TAPGO_ADMOB_BANNER_ID` | your Banner ID |
| `TAPGO_ADMOB_INTERSTITIAL_ID` | your Interstitial ID |
| `TAPGO_UPLOAD_KEYSTORE_BASE64` | your `.jks` file as base64 — on Mac/Linux: `base64 -w0 tapgo-upload.jks` (Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("tapgo-upload.jks"))`) |
| `TAPGO_UPLOAD_STORE_PASSWORD` | keystore password |
| `TAPGO_UPLOAD_KEY_ALIAS` | `tapgo-upload` |
| `TAPGO_UPLOAD_KEY_PASSWORD` | key password |

Then push a tag (e.g. `git tag v1.0.0 && git push origin v1.0.0`) or run **Actions → Release APK / AAB → Run workflow**. The GitHub Release will contain `TapGo-v1.0.0-play-store.aab` (upload this to Play) plus a signed release APK.

## 6. Check it worked
- Install the **release** APK: Settings → About should **not** say "Ads: Google test mode".
- Do **not** click your own live ads. Add your phone as a test device: AdMob → Settings → **Test devices** → Add (use the advertising ID from Android Settings → Google → Ads).
- New ad units can take a few hours to start serving; empty banners at first are normal.

## 7. Play Console declarations (must match)
- App content → **Ads** → *Yes, my app contains ads*.
- App content → **Advertising ID** → *Yes* → Advertising or marketing, Analytics, Fraud prevention.
- Data safety → as in `DATA_SAFETY_DRAFT.md`.

## 8. After the app is live
- AdMob → Apps → TapGo → **App settings → Add app store details** → link the Play listing.
- **app-ads.txt**: AdMob → Apps → View all apps → app-ads.txt → copy the line. Host it at the root of the *developer website* domain you entered in Play Console, e.g. a GitHub user site repo `king-of-flame.github.io` → file `app-ads.txt` → `https://king-of-flame.github.io/app-ads.txt`.

## Where ads appear (already coded, `core/ads/AdPolicy.kt`)
Banners on Home, Workflows, Settings, About (labelled "Advertisement"). One interstitial at most after a finished run, only after 3 finished runs, ≥ 3 runs and 10 min apart, max 3/day. Never in the floating controls, over other apps, while automation runs, during onboarding, on the permission screens or the Pro page. Remove Ads / Pro buyers see none.
