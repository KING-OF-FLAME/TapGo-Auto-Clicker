package io.github.kingofflame.tapgo.core.billing

/**
 * Google Play product ids. Prices live in Play Console, never in code.
 *
 * Subscriptions ([PLUS_SUB], [PRO_SUB], [MAX_SUB]) each have two base plans, [BASE_PLAN_MONTHLY] and
 * [BASE_PLAN_YEARLY]. Lifetime unlocks and Remove Ads are one-time products; [AD_PASS_7_DAYS] is a
 * consumable that can be bought again whenever it runs out.
 */
object ProductIds {
    const val REMOVE_ADS_LIFETIME = "remove_ads_lifetime"
    const val AD_PASS_7_DAYS = "remove_ads_7days"

    const val PLUS_LIFETIME = "plus_lifetime"
    const val PRO_LIFETIME = "pro_lifetime"
    const val MAX_LIFETIME = "max_lifetime"

    const val PLUS_SUB = "plus_sub"
    const val PRO_SUB = "pro_sub"
    const val MAX_SUB = "max_sub"

    const val BASE_PLAN_MONTHLY = "monthly"
    const val BASE_PLAN_YEARLY = "yearly"

    /** One-time products (Play type INAPP). */
    val inApp: List<String> = listOf(REMOVE_ADS_LIFETIME, AD_PASS_7_DAYS, PLUS_LIFETIME, PRO_LIFETIME, MAX_LIFETIME)

    /** Subscription products (Play type SUBS). */
    val subscriptions: List<String> = listOf(PLUS_SUB, PRO_SUB, MAX_SUB)

    /** Consumed right after purchase so they can be bought again. */
    val consumables: Set<String> = setOf(AD_PASS_7_DAYS)

    val all: List<String> = inApp + subscriptions

    /** The plan a product unlocks, or null for ad-only products. */
    fun tierOf(productId: String): Tier? = when (productId) {
        PLUS_LIFETIME, PLUS_SUB -> Tier.Plus
        PRO_LIFETIME, PRO_SUB -> Tier.Pro
        MAX_LIFETIME, MAX_SUB -> Tier.Max
        else -> null
    }

    fun lifetimeFor(tier: Tier): String? = when (tier) {
        Tier.Free -> null
        Tier.Plus -> PLUS_LIFETIME
        Tier.Pro -> PRO_LIFETIME
        Tier.Max -> MAX_LIFETIME
    }

    fun subscriptionFor(tier: Tier): String? = when (tier) {
        Tier.Free -> null
        Tier.Plus -> PLUS_SUB
        Tier.Pro -> PRO_SUB
        Tier.Max -> MAX_SUB
    }
}

/** Plans in ascending order: every plan includes everything below it. */
enum class Tier { Free, Plus, Pro, Max }

/** How long one ad pass removes ads for. */
const val AD_PASS_DURATION_MS: Long = 7L * 24 * 60 * 60 * 1000

/**
 * What the user has unlocked. Any paid plan implies ad-free; Remove Ads and the 7-day pass only
 * remove ads.
 */
data class Entitlements(
    val tier: Tier = Tier.Free,
    val removeAds: Boolean = false,
    /** End of the current 7-day ad pass (epoch ms), or 0. */
    val adPassUntilMs: Long = 0,
) {
    val plus: Boolean get() = tier >= Tier.Plus
    val pro: Boolean get() = tier >= Tier.Pro
    val max: Boolean get() = tier >= Tier.Max

    fun adPassActive(nowMs: Long = System.currentTimeMillis()): Boolean = adPassUntilMs > nowMs

    val adFree: Boolean get() = plus || removeAds || adPassActive()

    companion object {
        val Free = Entitlements()
    }
}

/** Extends an ad pass by [AD_PASS_DURATION_MS], stacking onto any time left. */
fun extendAdPass(currentUntilMs: Long, nowMs: Long): Long = maxOf(currentUntilMs, nowMs) + AD_PASS_DURATION_MS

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
            tier = owned.mapNotNull(ProductIds::tierOf).maxOrNull() ?: Tier.Free,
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
