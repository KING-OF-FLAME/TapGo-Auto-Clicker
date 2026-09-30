# Play Console launch runbook — TapGo

Click paths use Play Console terminology as of 2026; labels occasionally move — search the left navigation if something isn't where described. 🧑 = manual owner step.

## 0. Final preflight (do before opening Console)
- [ ] CI green on the release commit; tag created
- [ ] `./gradlew :app:bundleRelease -Ptapgo.requireProductionConfig=true` produced `app/build/outputs/bundle/release/app-release.aab` signed with the **upload key**
- [ ] About screen on a release build does **not** show "Ads: Google test mode"
- [ ] `/site` deployed; privacy URL opens publicly
- [ ] Support email replaced in `ui/navigation/Routes.kt` (`AppLinks.SUPPORT_EMAIL`), `docs/PRIVACY_POLICY.md`, `site/`
- [ ] Review video recorded & uploaded (unlisted)
- [ ] Screenshots, icon, feature graphic exported

## 1. Create/select app 🧑
All apps → **Create app** → App name `TapGo - Auto Clicker` → Default language `English (United States) – en-US` → App or game: **App** → Free or paid: **Free** → tick Developer Program Policies + US export laws declarations → **Create app**.

## 2. Package / application ID verification 🧑
The package name is fixed by the first uploaded bundle. Confirm it reads `io.github.kingofflame.tapgo` in Test and release → Latest releases after the first upload. **Never** upload the `.debug` variant.

## 3. App access 🧑
Policy and programs → **App content** → App access → **All functionality in my app is available without any access restrictions** → optionally add instructions from `REVIEWER_NOTES.md` → Save.

## 4. Ads declaration 🧑
App content → **Ads** → **Yes, my app contains ads** → Save.

## 5. Privacy policy URL 🧑
App content → **Privacy policy** → `https://king-of-flame.github.io/TapGo-Auto-Clicker/privacy.html` → Save.

## 6. Data safety 🧑
App content → **Data safety** → Start → follow `DATA_SAFETY_DRAFT.md` exactly (collects & shares: approximate location, app interactions, diagnostics, other performance, device IDs; collects purchase history; encrypted in transit: Yes) → Preview → Submit.

## 7. Target audience 🧑
App content → **Target audience and content** → Age groups: **18 and over** only → Appeal to children: No → Save.

## 8. Content rating 🧑
App content → **Content rating** → Start questionnaire → email → Category: **All other app types** (utility) → answer per `PLAY_CONSOLE_CHECKLIST.md` → Save → **Submit**.

## 9. AccessibilityService declaration 🧑
App content → **Accessibility API** (appears after uploading a bundle containing an AccessibilityService; may be listed under *Sensitive app permissions*) → "Is your app an accessibility tool?" **No** → describe core functionality & data use (paste from `ACCESSIBILITY_DECLARATION_DRAFT.md`) → confirm prominent disclosure → paste video link → Save.

## 10. Other permission declarations 🧑
App content → check for any additional sensitive-permission prompts. Expected: **Advertising ID** → Yes (Advertising or marketing, Analytics, Fraud prevention). No others expected; if Console asks about foreground services, check the merged manifest and answer truthfully.

## 11. Create one-time products 🧑
Monetize with Play → **Products → One-time products** → Create one-time product:
- Product ID `remove_ads_lifetime`, name *Remove Ads (Lifetime)*, description from `BILLING_SETUP.md` → Add purchase option (Buy) → Save → **Activate**.
- Product ID `pro_lifetime`, name *TapGo Pro (Lifetime)* → same → **Activate**.
(Requires the first AAB with BILLING to be uploaded to a track — do step 18 first if the button is disabled.)

## 12. Configure prices 🧑
Open each product → Purchase option → Price → **Set prices** → India **₹49** / **₹149** → let Console convert other countries (review rounding) → Save → Activate.

## 13. License testers 🧑
Play Console home (account level) → **Settings → License testing** → add tester Gmail list → Save.

## 14. Store listing metadata 🧑/🤖
Grow users → Store presence → **Main store listing**: App name, Short description, Full description ← `fastlane/metadata/android/en-US/*.txt`. Store settings: Category **Tools**, email, website `https://king-of-flame.github.io/TapGo-Auto-Clicker/`.

## 15. Icon 🧑/🤖
Main store listing → App icon → `branding/export/play-icon-512.png` (512×512, 32-bit PNG, ≤1 MB).

## 16. Feature graphic 🧑/🤖
Main store listing → Feature graphic → `branding/export/feature-graphic-1024x500.png`.

## 17. Screenshots 🧑/🤖
Main store listing → Phone screenshots → upload the 6 composed PNGs per `STORE_ASSET_BRIEF.md` (captured from the real release build). Optional 7" / 10" tablet screenshots only if you tested tablets.

## 18. Upload first AAB 🧑
Test and release → Testing → **Internal testing** → Create new release → (first time) accept **Play App Signing** → upload `app-release.aab` → Release name `1.0.0 (10000)` → Release notes ← `fastlane/metadata/android/en-US/changelogs/10000.txt` → Next → Save and publish.

## 19. Internal testing 🧑
Internal testing → Testers → create email list → copy **opt-in URL** → testers accept and install from Play.

## 20. Tester validation 🧑
Run `TEST_PLAN.md` sections A, B, D (billing with license testers), E on the Play-installed build; fill `DEVICE_TEST_MATRIX.md`.

## 21. Closed/open testing (only if required) 🧑
Dashboard → **Production access** panel. If your personal account created after Nov 2023 shows a testing requirement: Testing → **Closed testing** → create track → add the required number of opted-in testers → keep them opted in for the required consecutive days → **Apply for production** and answer the questionnaire. Organization accounts usually skip this.

## 22. Production release 🧑/🤖
Test and release → **Production** → Create new release → **Add from library** (the tested bundle) → release notes → Next.

## 23. Staged rollout 🧑/🤖
Set rollout percentage **10%** → Save → later Increase rollout 25% → 50% → 100% after checking Android vitals and reviews (`POST_LAUNCH.md`).

## 24. Review submission 🧑
**Publishing overview** → confirm all changes → **Send changes for review**. Watch the Inbox and Policy status.

## 25. Likely rejection points & fixes
| Rejection | Fix |
|---|---|
| Accessibility: disclosure missing/insufficient | Ensure video shows disclosure before Settings; text must mention data accessed/used/shared and have explicit consent; match declaration wording |
| Accessibility: "not core functionality" / unclear | Emphasise gestures via `dispatchGesture` are the core feature; attach video showing workflow execution |
| Accessibility: video missing/unclear | Re-record per script with touches visible; unlisted link accessible without login |
| Data safety mismatch (SDK data not declared) | Declare AdMob data types as in draft |
| Ads: "Contains ads" not declared | Update Ads declaration |
| Advertising ID declaration missing | Answer Yes with purposes |
| Metadata: keyword stuffing/promo claims | Use provided text; run `check-store-metadata.py` |
| Misleading/impersonation screenshots | Use only real TapGo screens; no third-party game UIs |
| Device & network abuse (automation of other apps) | Keep "Use responsibly" copy; no references to specific games/apps or ad clicking |
| Privacy policy link broken / missing Accessibility section | Deploy `/site`; keep §2 |
| Target API too low | Keep `targetSdk` ≥ 36 |
| Billing: products not found in review | Products must be **Active**; review uses Play's own tester accounts |

## 26. Post-approval verification 🧑
- Install from the public listing on a clean device; complete onboarding; run Quick Auto Click.
- Buy with a license tester in production (auto-refunded) to verify products are live.
- AdMob: link the app to the store listing; check app-ads.txt status after ~24 h.
- Android vitals & Pre-launch report: address crashes/accessibility warnings.

## What MUST be done manually by you
Account verification & payments profile · creating the app · all App content declarations (privacy, ads, access, data safety, audience, rating, Accessibility + video, advertising ID) · creating/activating products & prices · license testers · first AAB upload & Play App Signing enrollment · closed-testing requirement (if any) · sending for review · replacing placeholder support email · creating AdMob app/units/consent messages · generating the upload keystore.

## What can be automated later
AAB uploads, track promotion, staged rollout changes, store listing text, screenshots, release notes (fastlane `internal`, `promote`, `metadata` lanes with a service account).
