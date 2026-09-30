# Monetization

## Tiers
| | Free | Remove Ads Lifetime | Pro Lifetime |
|---|---|---|---|
| Tap, multi-tap, swipe, hold, wait, chains | ✔ | ✔ | ✔ |
| Quick Auto Click | ✔ | ✔ | ✔ |
| Whole-workflow repeat | ✔ | ✔ | ✔ |
| Saved workflows | 3 | 3 | Unlimited |
| Section loops, double tap | — | — | ✔ |
| Import / export | — | — | ✔ |
| Ads | Yes | No | No |
| India price target | — | ₹49 | ₹149 |

Product IDs: `remove_ads_lifetime`, `pro_lifetime` (one-time, non-consumable). Prices are read at runtime from Play (`ProductDetails.formattedPrice`); the app never hard-codes display prices. Rules live in `core/gate/FeatureGate.kt` and `core/billing/Entitlements.kt`.

## Principles
- Free tier stays genuinely useful; limits are about volume and advanced editing, not basic clicking.
- No subscriptions in V1, no fake countdowns, no pre-checked upsells, no paywall on first launch.
- Paywall and purchase flows never show ads.
- A workflow that uses Pro steps can still be viewed/edited after a refund, but won't run until the Pro steps are disabled or Pro is restored.

## Ads
See `ADS_DECLARATION_DRAFT.md` and `ADMOB_SETUP.md`. Frequency caps (local constants in `AdConfig`): grace of 3 finished runs, ≥ 3 runs and ≥ 10 minutes between interstitials, max 3/day; banners on Home, Workflows, Settings, About only.

## Pricing experiments
See `POST_LAUNCH.md`.
