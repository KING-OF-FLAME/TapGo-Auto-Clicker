# Google Play Billing setup

Library: `com.android.billingclient:billing-ktx:9.1.0` (Play accepts PBL 9 for new apps/updates until Aug 31 2028). Implementation: `app/src/main/java/io/github/kingofflame/tapgo/billing/BillingRepository.kt`.

## 1. Prerequisites
1. A Google Play developer account with a **payments profile** (Play Console → Setup → Payments profile).
2. Upload at least one build with the `BILLING` permission (merged automatically by the library) to any track (internal testing is fine). Products can only be created after that.

## 2. Create the one-time products
Play Console → *TapGo* → **Monetize with Play → Products → One-time products → Create one-time product**.

| Field | Remove Ads | Pro |
|---|---|---|
| Product ID (permanent!) | `remove_ads_lifetime` | `pro_lifetime` |
| Name | Remove Ads (Lifetime) | TapGo Pro (Lifetime) |
| Description | Removes all ads forever. Keeps free features. | Unlimited workflows, section loops, double tap, import/export and no ads. |
| Purchase option | Buy, non-consumable (default "Buy" purchase option) | same |
| Default price | Set India to **₹49**, then "Update exchange rates"/review other countries | Set India to **₹149**, then review other countries |
| Tax category | Digital app / software (per Console guidance) | same |

**Activate** both products. The app queries them as `ProductType.INAPP` and shows Play's localized `formattedPrice`.

## 3. License testers
Play Console (account level) → **Settings → License testing** → add tester Gmail accounts → License response `RESPOND_NORMALLY`. Testers must be on a testing track and install from the Play Store link (not sideloaded) for purchases to work. Test purchases are free and auto-refund.

## 4. How the app handles purchases
| Situation | Behaviour |
|---|---|
| Cold start / offline | Cached entitlement from DataStore applied immediately |
| Connected | `queryPurchasesAsync(INAPP)` → authoritative; refunds/revocations remove access |
| New purchase `PURCHASED` | Snackbar, re-query, **acknowledge** within 3 days (else Play auto-refunds) |
| `PENDING` (e.g. cash payment) | No access; "payment pending" card; granted when Play reports PURCHASED |
| `USER_CANCELED` | Snackbar only |
| `ITEM_ALREADY_OWNED` | Re-query ("restore") |
| Disconnect | Exponential backoff reconnect (1 s → 60 s) |
| Billing unavailable | Paywall shows message; cached entitlement still honoured |
| Restore | "Restore purchases" button re-queries Play |

Pro implies ad-free; Remove Ads does not unlock Pro.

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
