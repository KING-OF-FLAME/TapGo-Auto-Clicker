package io.github.kingofflame.tapgo.core.billing

object ProductIds {
    const val REMOVE_ADS_LIFETIME = "remove_ads_lifetime"
    const val PRO_LIFETIME = "pro_lifetime"

    val all: List<String> = listOf(REMOVE_ADS_LIFETIME, PRO_LIFETIME)
}

/** What the user has unlocked. Pro always implies ad-free; Remove Ads does not unlock Pro features. */
data class Entitlements(
    val pro: Boolean = false,
    val removeAds: Boolean = false,
) {
    val adFree: Boolean get() = pro || removeAds

    companion object {
        val Free = Entitlements()
    }
}

enum class PurchaseStatus { Purchased, Pending, Unknown }

/** Platform-independent view of a Play purchase. */
data class PurchaseRecord(
    val productIds: List<String>,
    val status: PurchaseStatus,
    val acknowledged: Boolean,
    val purchaseToken: String,
)

object EntitlementResolver {
    /** Only completed purchases grant access; pending purchases never do. */
    fun resolve(purchases: List<PurchaseRecord>): Entitlements {
        val owned = purchases
            .filter { it.status == PurchaseStatus.Purchased }
            .flatMap { it.productIds }
            .toSet()
        return Entitlements(
            pro = ProductIds.PRO_LIFETIME in owned,
            removeAds = ProductIds.REMOVE_ADS_LIFETIME in owned,
        )
    }

    /** Purchases that must be acknowledged within 3 days or Play refunds them automatically. */
    fun needingAcknowledgement(purchases: List<PurchaseRecord>): List<PurchaseRecord> =
        purchases.filter { it.status == PurchaseStatus.Purchased && !it.acknowledged }

    fun hasPending(purchases: List<PurchaseRecord>): Boolean = purchases.any { it.status == PurchaseStatus.Pending }
}

/** Entitlements persisted locally so the app works offline. */
data class CachedEntitlements(val entitlements: Entitlements, val verifiedAtMs: Long)

/**
 * Reconciles the local cache with Google Play.
 *
 * - A successful Play query is authoritative: it replaces the cache, including revocations (refunds).
 * - If Play cannot be reached, the cache is trusted for [offlineGraceMs]; afterwards it still
 *   applies (the user paid) but is reported as stale so the app retries reconciliation.
 *
 * Client-only verification can be bypassed on rooted/modified devices; see docs/BILLING_SETUP.md.
 */
class EntitlementReconciler(private val offlineGraceMs: Long = 30L * 24 * 60 * 60 * 1000) {

    data class Result(val entitlements: Entitlements, val cache: CachedEntitlements?, val stale: Boolean)

    fun onPlayResult(purchases: List<PurchaseRecord>, nowMs: Long): Result {
        val entitlements = EntitlementResolver.resolve(purchases)
        return Result(entitlements, CachedEntitlements(entitlements, nowMs), stale = false)
    }

    fun onPlayUnavailable(cache: CachedEntitlements?, nowMs: Long): Result {
        if (cache == null) return Result(Entitlements.Free, null, stale = true)
        val stale = nowMs - cache.verifiedAtMs > offlineGraceMs || nowMs < cache.verifiedAtMs
        return Result(cache.entitlements, cache, stale)
    }
}
