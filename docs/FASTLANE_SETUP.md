# Fastlane & Google Play Developer API

Fastlane is prepared for **later** releases. It is optional; everything can be done in Play Console.

## Important first-release limitation
The Google Play Developer Publishing API **cannot replace every first-time step**. You must do these manually in Play Console first: create the app, accept declarations and policies, complete App content (privacy policy, ads, app access, Data safety, target audience, content rating, Accessibility declaration), set up the store listing at least once, configure pricing/distribution, create in-app products, and upload the **first AAB** manually (and, for new personal accounts, complete the closed-testing requirement). After the app exists and API access is configured, later bundle uploads, track promotion and listing text/screenshots can be automated.

## Setup
1. Install Ruby 3.x and Bundler, then `bundle install` (uses `Gemfile`).
2. Google Cloud: create a project → enable **Google Play Android Developer API** → create a **service account** → create a JSON key (store outside the repo, e.g. `~/secure/play-service-account.json`).
3. Play Console → **Users and permissions** → Invite the service account email → grant app-level permissions: *View app information*, *Release to testing tracks*, *Release to production* (optional), *Manage store presence*.
4. `export SUPPLY_JSON_KEY=~/secure/play-service-account.json` (never commit the JSON; `.gitignore` covers common names).
5. `bundle exec fastlane validate_key` to check access.

## Lanes (`fastlane/Fastfile`)
| Lane | What it does |
|---|---|
| `fastlane ci` | Unit tests + lint + debug build |
| `fastlane internal` | `bundleRelease -Ptapgo.requireProductionConfig=true`, upload AAB to **internal** track as draft |
| `fastlane promote from:internal to:production rollout:0.1` | Promote a release with staged rollout |
| `fastlane metadata` | Upload listing text from `fastlane/metadata/android` (no binaries) |

Screenshots: put PNGs in `fastlane/metadata/android/en-US/images/phoneScreenshots/` (1.png … 8.png), `featureGraphic.png`, `icon.png` before running `metadata` with `skip_upload_images:false`.
