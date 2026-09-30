# Data safety form — draft answers

Based on the actual code at audit time (no TapGo backend; SDKs: Google Mobile Ads 25.5.0, UMP 4.0.0, Play Billing 9.1.0). Re-check Google's current SDK data-disclosure pages before submitting:
- Mobile Ads SDK: https://developers.google.com/admob/android/privacy/play-data-disclosure
- Play Billing: https://developer.android.com/google/play/billing/data-safety (if unavailable, Google's SDK index: https://play.google.com/sdks)

> ⚠️ Do **not** answer "No data collected". The Mobile Ads SDK collects and shares data for free users.

## SDK / data inventory
| Component | Data types | Collected? | Shared? | Purposes | Optional? |
|---|---|---|---|---|---|
| TapGo app code | Workflows, preferences (on-device only) | **No** (never leaves device) | No | App functionality | — |
| AccessibilityService | Gesture injection only; no content read | **No** | No | App functionality | — |
| Google Mobile Ads SDK (+UMP) | Device or other IDs (advertising ID, app set ID); Approximate location (from IP); App interactions (ad interactions); Diagnostics (crash/performance of SDK); Other app performance data | **Yes** | **Yes** (to Google as ad provider) | Advertising or marketing; Analytics; Fraud prevention, security and compliance | Not optional for free users (users can buy ad-free); personalization depends on consent |
| Google Play Billing | Purchase history | **Yes** (by Google Play) | No (Google acts on developer's behalf / as platform) | App functionality (unlock purchases) | Only when purchasing |

## Form answers
**Does your app collect or share any of the required user data types?** Yes.

**Is all of the user data collected by your app encrypted in transit?** Yes (Google SDKs use TLS).

**Do you provide a way for users to request that their data is deleted?** Choose "No" for developer-held data (none is held) — or, if the form requires, describe: "TapGo stores no data on its own servers. Clearing app storage or uninstalling deletes all app data. Ad data is managed by Google; users can reset their advertising ID."

### Data types
| Category → type | Collected | Shared | Ephemeral? | Required/Optional | Purposes |
|---|---|---|---|---|---|
| Location → Approximate location | Yes | Yes | No | Required (free tier) | Advertising or marketing, Analytics, Fraud prevention |
| Financial info → Purchase history | Yes | No | No | Optional | App functionality |
| App activity → App interactions | Yes | Yes | No | Required (free tier) | Advertising or marketing, Analytics |
| App info and performance → Diagnostics | Yes | Yes | No | Required (free tier) | Analytics, Fraud prevention |
| App info and performance → Other app performance data | Yes | Yes | No | Required (free tier) | Analytics |
| Device or other IDs | Yes | Yes | No | Required (free tier) | Advertising or marketing, Analytics, Fraud prevention |

Not collected: personal info (name, email, user IDs), messages, photos/videos, audio, files and docs, calendar, contacts, web browsing, health, precise location.

## Security practices section
- Data encrypted in transit: **Yes**.
- Independent security review: **No** (unless you commission one).
- Committed to Play Families policy: **No** (app is not for children).

Keep this file, `PRIVACY_POLICY.md`, the in-app Privacy screen (`feature/privacy/PrivacyScreen.kt`) and the Console form consistent.
