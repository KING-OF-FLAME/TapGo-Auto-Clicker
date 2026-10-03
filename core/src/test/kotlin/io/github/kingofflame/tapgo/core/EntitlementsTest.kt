package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.billing.CachedEntitlements
import io.github.kingofflame.tapgo.core.billing.EntitlementReconciler
import io.github.kingofflame.tapgo.core.billing.EntitlementResolver
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.core.billing.PurchaseRecord
import io.github.kingofflame.tapgo.core.billing.PurchaseStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EntitlementsTest {
    private fun purchase(id: String, status: PurchaseStatus = PurchaseStatus.Purchased, ack: Boolean = true) =
        PurchaseRecord(listOf(id), status, ack, "token-$id")

    @Test
    fun `no purchases means free`() {
        assertEquals(Entitlements.Free, EntitlementResolver.resolve(emptyList()))
        assertFalse(Entitlements.Free.adFree)
    }

    @Test
    fun `pro implies ad free`() {
        val e = EntitlementResolver.resolve(listOf(purchase(ProductIds.PRO_LIFETIME)))
        assertTrue(e.pro)
        assertTrue(e.adFree)
    }

    @Test
    fun `remove ads does not unlock pro`() {
        val e = EntitlementResolver.resolve(listOf(purchase(ProductIds.REMOVE_ADS_LIFETIME)))
        assertTrue(e.adFree)
        assertFalse(e.pro)
    }

    @Test
    fun `pending purchases grant nothing`() {
        val purchases = listOf(purchase(ProductIds.PRO_LIFETIME, PurchaseStatus.Pending, ack = false))
        assertEquals(Entitlements.Free, EntitlementResolver.resolve(purchases))
        assertTrue(EntitlementResolver.hasPending(purchases))
        assertTrue(EntitlementResolver.needingAcknowledgement(purchases).isEmpty())
    }

    @Test
    fun `unacknowledged purchases are listed for acknowledgement`() {
        val p = purchase(ProductIds.PRO_LIFETIME, ack = false)
        assertEquals(listOf(p), EntitlementResolver.needingAcknowledgement(listOf(p, purchase(ProductIds.REMOVE_ADS_LIFETIME))))
    }

    @Test
    fun `unknown product ids are ignored`() {
        assertEquals(Entitlements.Free, EntitlementResolver.resolve(listOf(purchase("something_else"))))
    }

    @Test
    fun `play result is authoritative and revokes refunded purchases`() {
        val reconciler = EntitlementReconciler()
        val result = reconciler.onPlayResult(emptyList(), nowMs = 10)
        assertEquals(Entitlements.Free, result.entitlements)
        assertEquals(CachedEntitlements(Entitlements.Free, 10), result.cache)
    }

    @Test
    fun `offline uses cache and flags staleness after grace`() {
        val reconciler = EntitlementReconciler(offlineGraceMs = 100)
        val cache = CachedEntitlements(Entitlements.lifetime(Tier.Pro), verifiedAtMs = 1_000)
        val fresh = reconciler.onPlayUnavailable(cache, nowMs = 1_050)
        assertTrue(fresh.entitlements.pro)
        assertFalse(fresh.stale)
        val stale = reconciler.onPlayUnavailable(cache, nowMs = 5_000)
        assertTrue(stale.entitlements.pro)
        assertTrue(stale.stale)
        assertTrue(reconciler.onPlayUnavailable(cache, nowMs = 10).stale) // clock moved backwards
        assertEquals(Entitlements.Free, reconciler.onPlayUnavailable(null, 0).entitlements)
    }
}
