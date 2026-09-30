# Play Console checklist

Legend: 🧑 = must be done manually by the owner in Play Console · 🤖 = can be automated later (fastlane/API).

## Account & app
- [ ] 🧑 Developer account verified (identity, contact, payments profile for IAP)
- [ ] 🧑 Create app: name "TapGo - Auto Clicker", default language English (United States), App, Free, accept declarations
- [ ] 🧑 Package name set by first upload: `io.github.kingofflame.tapgo` (permanent)

## App content (Policy → App content)
- [ ] 🧑 Privacy policy URL: `https://king-of-flame.github.io/TapGo-Auto-Clicker/privacy.html` (deploy `/site` first)
- [ ] 🧑 App access: "All functionality available without special access" + reviewer instructions from `REVIEWER_NOTES.md`
- [ ] 🧑 Ads: **Yes, contains ads** (`ADS_DECLARATION_DRAFT.md`)
- [ ] 🧑 Content rating questionnaire → Category "Utility, Productivity, Communication, or Other"; answer No to violence/sexual/drugs/gambling; "Users can interact"? No; "Shares location"? No; "Digital purchases"? Yes. Expect Everyone / PEGI 3 / IARC 3+.
- [ ] 🧑 Target audience: **18 and over** (recommended; avoids Families obligations for an automation utility with ads). Not "appealing to children".
- [ ] 🧑 News app: No · COVID-19 tracing: No · Government app: No · Financial features: None · Health: None
- [ ] 🧑 Data safety (`DATA_SAFETY_DRAFT.md`)
- [ ] 🧑 Advertising ID: Yes (Advertising/marketing, Analytics, Fraud prevention)
- [ ] 🧑 **Accessibility API declaration** (`ACCESSIBILITY_DECLARATION_DRAFT.md`) + video link (`ACCESSIBILITY_REVIEW_VIDEO_SCRIPT.md`)
- [ ] 🧑 Sensitive permissions: none besides Accessibility (no SMS/Call log/All files/Exact alarm/Foreground service types in the merged manifest — verify)

## Store presence
- [ ] 🧑/🤖 Main store listing text (`fastlane/metadata/android/en-US`)
- [ ] 🧑/🤖 App icon 512×512 (`branding/export/play-icon-512.png`)
- [ ] 🧑/🤖 Feature graphic 1024×500 (`branding/export/feature-graphic-1024x500.png`)
- [ ] 🧑/🤖 ≥ 4 phone screenshots of the real app (plan: 6, `STORE_ASSET_BRIEF.md`)
- [ ] 🧑 Category Tools, contact email, website
- [ ] 🧑 Store settings → App category/tags

## Monetization
- [ ] 🧑 Payments profile linked
- [ ] 🧑 Create & activate `remove_ads_lifetime` (₹49) and `pro_lifetime` (₹149) (`BILLING_SETUP.md`) — requires a build with BILLING uploaded first
- [ ] 🧑 License testers added

## Release
- [ ] 🧑 Upload first AAB to Internal testing; add testers; install from opt-in link; run TEST_PLAN smoke tests
- [ ] 🧑 If the account is a **new personal account**: closed test with the required number of testers for the required continuous period (check Console "Production access" dashboard for the exact current requirement), then apply for production access
- [ ] 🧑/🤖 Production release with staged rollout
- [ ] 🧑 Send for review; monitor Policy status & inbox

## Automation later (🤖)
Bundle uploads to tracks, promotion and staged rollout percentages, listing text, screenshots and release notes via `fastlane` (`FASTLANE_SETUP.md`).
