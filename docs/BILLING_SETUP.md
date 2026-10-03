# Google Play Billing setup

Library: `com.android.billingclient:billing-ktx:9.1.0` (Play accepts PBL 9 for new apps/updates until Aug 31 2028). Implementation: `app/src/main/java/io/github/kingofflame/tapgo/billing/BillingRepository.kt`.

## 1. Prerequisites
1. A Google Play developer account with a **payments profile** (Play Console → Setup → Payments profile).
2. Upload at least one build with the `BILLING` permission (merged automatically by the library) to any track (internal testing is fine). Products can only be created after that.

## 2. Plans and products

TapGo sells three plans. Each plan includes everything in the plans below it.

| Plan | Unlocks |
|---|---|
| **Plus** | No ads, unlimited saved workflows, double tap, run history |
| **Pro** | Plus + section loops, multi-finger tap, scheduled start, import/export |
| **Max** | Pro + Watch Me recorder, runs up to 24 hours |

Product IDs are permanent — type them exactly. The app reads prices from Play, so you can change prices any time without an app update.

### 2a. One-time products
Play Console → *TapGo* → **Monetize with Play → Products → One-time products → Create one-time product**.

| Product ID | Name | Type | Suggested India price |
|---|---|---|---|
| `plus_lifetime` | TapGo Plus (Lifetime) | Buy (non-consumable) | ₹79 |
| `pro_lifetime` *(exists)* | TapGo Pro (Lifetime) | Buy (non-consumable) | ₹149 |
| `max_lifetime` | TapGo Max (Lifetime) | Buy (non-consumable) | ₹249 |
| `remove_ads_lifetime` *(exists)* | Remove Ads forever | Buy (non-consumable) | ₹49 |
| `remove_ads_7days` | Ad-free for 7 days | Buy — the app **consumes** it so it can be bought again | ₹10 |

For each one: set India's price, then use **"Set prices for other countries"** / review the converted prices, set the tax category, **Save**, then **Activate**.

### 2b. Subscriptions
Play Console → **Monetize with Play → Products → Subscriptions → Create subscription**. Create three subscriptions; each needs **two base plans** with these exact IDs:

| Subscription ID | Name | Base plan `monthly` (auto-renewing, 1 month) | Base plan `yearly` (auto-renewing, 1 year) |
|---|---|---|---|
| `plus_sub` | TapGo Plus | ₹19 | ₹99 |
| `pro_sub` | TapGo Pro | ₹29 | ₹149 |
| `max_sub` | TapGo Max | ₹49 | ₹249 |

Steps per subscription: Create subscription → fill name + benefits → **Add base plan** → Base plan ID `monthly`, type *Auto-renewing*, billing period *Monthly*, grace period default → set price → **Activate**; repeat with `yearly` / *Yearly*. Offers (free trial, intro price) are optional; the app shows the base-plan price.

Prices above follow the "cheap lifetime" choice: lifetime costs about the same as one year, so most people can afford it. If you later want more people on subscriptions, raise lifetime to ~1.5–2× the yearly price.

## 3. License testers
Play Console (account level) → **Settings → License testing** → add tester Gmail accounts → License response `RESPOND_NORMALLY`. Testers must be on a testing track and install from the Play Store link (not sideloaded) for purchases to work. Test purchases are free and auto-refund.

## 4. How the app handles purchases
| Situation | Behaviour |
|---|---|
| Cold start / offline | Cached entitlement from DataStore applied immediately |
| Connected | `queryPurchasesAsync` for INAPP **and** SUBS → authoritative; refunds, revocations and expired subscriptions remove access |
| New purchase `PURCHASED` | Snackbar, re-query, **acknowledge** within 3 days (else Play auto-refunds) |
| `PENDING` (e.g. cash payment) | No access; "payment pending" card; granted when Play reports PURCHASED |
| `USER_CANCELED` | Snackbar only |
| `ITEM_ALREADY_OWNED` | Re-query ("restore") |
| Disconnect | Exponential backoff reconnect (1 s → 60 s) |
| Billing unavailable | Paywall shows message; cached entitlement still honoured |
| Restore | "Restore purchases" button re-queries Play |

Any plan implies ad-free; Remove Ads and the 7-day pass do not unlock plan features. The 7-day pass is consumed right after purchase and its end time is stored on the device (each purchase token counts once), so buying it again adds 7 more days. Debug builds (the `-test.apk`) unlock **Max** for testing; release builds never do.

## 5. Security limitation of client-only V1
There is no backend, so purchase tokens are not verified server-side and the local cache could be tampered with on rooted/modified devices. This is an accepted V1 risk for low-price lifetime unlocks. Upgrade path: add a small server that calls the Google Play Developer API `purchases.products.get` and have `BillingRepository.handlePurchases` verify before granting; consider Play Integrity API.

## 6. Billing test matrix
| # | Case | Steps | Expected |
|---|---|---|---|
| B1 | Prices load | Open Pro tab online | Localized prices, "Buy for …" buttons |
| B2 | Buy Remove Ads | Tester buys `remove_ads_lifetime` | Ads disappear immediately; Pro features still locked |
| B3 | Buy Pro | Tester buys `pro_lifetime` | Ads gone, unlimited workflows, loops/double tap/import unlocked |
| B4 | Cancel | Back out of Play sheet | "Purchase cancelled", nothing unlocked |
| B5 | Slow test card (pending) | Use "Slow test card, approves after a few minutes" | Pending card; unlocks after approval without restart |
| B6 | Declined card | "Test card, always declines" | Error snackbar, nothing unlocked |
| B7 | Reinstall/restore | Uninstall, reinstall, open Pro | Entitlement restored automatically / via Restore |
| B8 | Refund | Refund in Order management | After next query, entitlement removed |
| B9 | Offline | Airplane mode, cold start | Cached entitlement applied; paywall shows unavailable message |
| B10 | Acknowledge | Buy, wait 3+ days | Not auto-refunded |
| B11 | Already owned | Try buying owned product | "already own" → restored |
