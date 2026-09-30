# Ads declaration & Advertising ID (draft)

## App content → Ads
**Does your app contain ads?** → **Yes, my app contains ads.**
The free tier shows Google AdMob ads. Users who buy *Remove Ads Lifetime* or *Pro Lifetime* see none.

## App content → Advertising ID
**Does your app use advertising ID?** → **Yes.**
Purposes: **Advertising or marketing**, **Analytics**, **Fraud prevention, security, and compliance** (via Google Mobile Ads SDK). The `com.google.android.gms.permission.AD_ID` permission is merged from `play-services-ads` — do not remove it while ads are enabled.

## Placement summary (for your records and for reviewers)
| Placement | Where | Rules |
|---|---|---|
| Native Advanced card, labelled "Ad" with AdChoices | Home (below recent workflows) | Same rules as banners |
| Anchored adaptive banner, labelled "Advertisement" | Workflows, Settings, About | Only after onboarding, after UMP allows requests, not while automation or floating controls are active, never for ad-free users |
| Interstitial | When the user returns to TapGo after a run finished/stopped | ≥ 3 total finished runs before the first one; ≥ 3 runs and ≥ 10 min between interstitials; ≤ 3 per day; never during onboarding, disclosure, paywall or automation |
| Never | Floating overlay, over other apps, disclosure/permission screens, editor, Quick setup, paywall, before a requested action | Enforced centrally by `core/ads/AdPolicy.kt` (unit-tested) |

All values are local constants in `AdConfig` (no remote config).

## Families
Not designed for children; target audience 18+. Do not opt into Designed for Families.
