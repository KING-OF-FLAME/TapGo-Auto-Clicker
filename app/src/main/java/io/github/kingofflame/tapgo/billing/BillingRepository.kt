package io.github.kingofflame.tapgo.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import io.github.kingofflame.tapgo.BuildConfig
import io.github.kingofflame.tapgo.core.billing.EntitlementReconciler
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.PlanChange
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.core.billing.PurchaseRecord
import io.github.kingofflame.tapgo.core.billing.PurchaseStatus
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Localized product info as returned by Google Play. Prices are never hard-coded.
 * For subscriptions there is one offer per base plan ([basePlanId] = monthly / yearly).
 */
data class ProductOffer(
    val productId: String,
    val title: String,
    val description: String,
    val formattedPrice: String?,
    val basePlanId: String? = null,
    val offerToken: String? = null,
)

/** Key in [BillingRepository.products]: the product id, plus ":basePlan" for subscriptions. */
fun offerKey(productId: String, basePlanId: String? = null): String =
    if (basePlanId == null) productId else "$productId:$basePlanId"

sealed interface BillingStatus {
    data object Connecting : BillingStatus
    data object Ready : BillingStatus
    data class Unavailable(val message: String) : BillingStatus
}

sealed interface PurchaseEvent {
    data class Purchased(val productId: String) : PurchaseEvent
    data object Pending : PurchaseEvent
    data object Cancelled : PurchaseEvent
    data object AlreadyOwned : PurchaseEvent

    /** The plan is already included in a lifetime unlock; nothing to buy. */
    data object AlreadyIncluded : PurchaseEvent

    /** A downgrade was accepted; it starts at the next renewal. */
    data object DowngradeScheduled : PurchaseEvent
    data class Error(val message: String) : PurchaseEvent
}

/**
 * Google Play Billing for TapGo's plans (Plus / Pro / Max as monthly or yearly subscriptions or
 * lifetime unlocks), Remove Ads, and the consumable 7-day ad pass. Entitlements are cached locally for offline
 * use and reconciled with Play whenever a connection is available.
 *
 * Security note: V1 has no backend, so purchase tokens are not verified server-side.
 * The code is structured so a verification step can be added in [handlePurchases] later.
 */
class BillingRepository(
    context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : PurchasesUpdatedListener {

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private val reconciler = EntitlementReconciler()

    private val _entitlements = MutableStateFlow(withDebugUnlock(Entitlements.Free))
    val entitlements: StateFlow<Entitlements> = _entitlements.asStateFlow()

    /** Purchases from Play (or the offline cache), before the ad pass is merged in. */
    private var base: Entitlements = Entitlements.Free
    private var adPassJob: Job? = null

    /**
     * Debug (test APK) builds unlock every plan so all features can be tried without paying.
     * Never in release builds.
     */
    private fun withDebugUnlock(e: Entitlements): Entitlements =
        if (BuildConfig.DEBUG_UNLOCK_PRO) e.copy(lifetimeTier = Tier.Max) else e

    /** Publishes [base] merged with the ad pass, and re-publishes when the pass runs out. */
    private suspend fun publish() {
        val now = clock()
        val until = settings.adPassUntilMs.first().takeIf { it > now } ?: 0L
        _entitlements.value = withDebugUnlock(base.copy(adPassUntilMs = until))
        adPassJob?.cancel()
        if (until > 0) {
            adPassJob = scope.launch {
                delay(until - now + 1_000)
                publish()
            }
        }
    }

    private val _products = MutableStateFlow<Map<String, ProductOffer>>(emptyMap())
    val products: StateFlow<Map<String, ProductOffer>> = _products.asStateFlow()

    private val _status = MutableStateFlow<BillingStatus>(BillingStatus.Connecting)
    val status: StateFlow<BillingStatus> = _status.asStateFlow()

    private val _pending = MutableStateFlow(false)
    val hasPendingPurchase: StateFlow<Boolean> = _pending.asStateFlow()

    private val _events = MutableSharedFlow<PurchaseEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PurchaseEvent> = _events.asSharedFlow()

    private var details: Map<String, ProductDetails> = emptyMap()

    /** The active subscription Play last reported, needed to switch plans instead of stacking them. */
    private var activeSubscription: Purchase? = null
    private var retryDelayMs = INITIAL_RETRY_MS
    private var retryJob: Job? = null

    init {
        // Offline-first: show cached entitlements immediately.
        scope.launch {
            settings.cachedEntitlements.first()?.let { base = it.entitlements }
            publish()
        }
    }

    fun start() {
        if (client.isReady) {
            refresh()
            return
        }
        if (client.connectionState == BillingClient.ConnectionState.CONNECTING) return
        _status.value = BillingStatus.Connecting
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                scope.launch {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        retryDelayMs = INITIAL_RETRY_MS
                        _status.value = BillingStatus.Ready
                        refresh()
                    } else {
                        _status.value = BillingStatus.Unavailable(describe(result))
                        useCacheOffline()
                        if (result.responseCode != BillingClient.BillingResponseCode.BILLING_UNAVAILABLE) scheduleRetry()
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                scope.launch {
                    _status.value = BillingStatus.Connecting
                    scheduleRetry()
                }
            }
        })
    }

    /** Re-queries products and purchases ("Restore purchases"). */
    fun refresh() {
        if (!client.isReady) {
            start()
            return
        }
        queryProducts()
        queryPurchases()
    }

    /**
     * Starts Google Play checkout. [basePlanId] picks monthly / yearly for subscriptions.
     * Returns false if the product details are not loaded yet.
     */
    fun launchPurchase(activity: Activity, productId: String, basePlanId: String? = null): Boolean {
        val productDetails = details[productId] ?: return false
        val target = ProductIds.tierOf(productId)
        if (target != null && PlanChange.alreadyCovered(_entitlements.value, target)) {
            _events.tryEmit(PurchaseEvent.AlreadyIncluded)
            return true
        }
        val detailsParams = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(productDetails)
        val builder = BillingFlowParams.newBuilder()
        var change = PlanChange.Kind.New
        if (productId in ProductIds.subscriptions) {
            val token = _products.value[offerKey(productId, basePlanId)]?.offerToken ?: return false
            detailsParams.setOfferToken(token)
            val current = activeSubscription
            val currentTier = current?.products?.mapNotNull(ProductIds::tierOf)?.maxOrNull() ?: Tier.Free
            change = PlanChange.kind(currentTier, target ?: Tier.Free)
            if (current != null && change != PlanChange.Kind.New) {
                builder.setSubscriptionUpdateParams(
                    BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                        .setOldPurchaseToken(current.purchaseToken)
                        .setSubscriptionReplacementMode(replacementMode(change))
                        .build(),
                )
            }
        }
        pendingChange = change
        val params = builder
            .setProductDetailsParamsList(listOf(detailsParams.build()))
            .build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            _events.tryEmit(PurchaseEvent.AlreadyOwned)
            queryPurchases()
        } else if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _events.tryEmit(PurchaseEvent.Error(describe(result)))
        }
        return true
    }

    private var pendingChange = PlanChange.Kind.New

    /**
     * Upgrades take effect now and charge the prorated difference; downgrades wait for the next
     * renewal so the user keeps what they paid for; monthly <-> yearly switches now with credit.
     */
    @Suppress("DEPRECATION")
    private fun replacementMode(kind: PlanChange.Kind): Int = when (kind) {
        PlanChange.Kind.Upgrade -> BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.CHARGE_PRORATED_PRICE
        PlanChange.Kind.Downgrade -> BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.DEFERRED
        PlanChange.Kind.ChangePeriod, PlanChange.Kind.New ->
            BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        scope.launch {
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    purchases.orEmpty().forEach { purchase ->
                        when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED -> if (pendingChange == PlanChange.Kind.Downgrade) {
                                _events.tryEmit(PurchaseEvent.DowngradeScheduled)
                            } else {
                                purchase.products.forEach { _events.tryEmit(PurchaseEvent.Purchased(it)) }
                            }
                            Purchase.PurchaseState.PENDING -> _events.tryEmit(PurchaseEvent.Pending)
                            else -> Unit
                        }
                    }
                    // Re-query so the full, authoritative purchase list drives entitlements.
                    queryPurchases()
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> _events.tryEmit(PurchaseEvent.Cancelled)
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    _events.tryEmit(PurchaseEvent.AlreadyOwned)
                    queryPurchases()
                }
                else -> _events.tryEmit(PurchaseEvent.Error(describe(result)))
            }
        }
    }

    private fun queryProducts() {
        // Play requires one product type per query.
        queryProductsOfType(ProductIds.inApp, BillingClient.ProductType.INAPP)
        queryProductsOfType(ProductIds.subscriptions, BillingClient.ProductType.SUBS)
    }

    private fun queryProductsOfType(ids: List<String>, type: String) {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                ids.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(type)
                        .build()
                },
            )
            .build()
        client.queryProductDetailsAsync(params) { result, queryResult ->
            scope.launch {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val list = queryResult.productDetailsList
                    details = details + list.associateBy { it.productId }
                    val offers = list.flatMap { it.toOffers() }
                    _products.value = _products.value + offers.associateBy { offerKey(it.productId, it.basePlanId) }
                }
            }
        }
    }

    private fun queryPurchases() {
        val collected = mutableListOf<Purchase>()
        var remaining = 2
        var failed = false
        fun query(type: String) {
            val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
            client.queryPurchasesAsync(params) { result, purchases ->
                scope.launch {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) collected += purchases else failed = true
                    if (--remaining == 0) {
                        if (failed) useCacheOffline() else handlePurchases(collected)
                    }
                }
            }
        }
        query(BillingClient.ProductType.INAPP)
        query(BillingClient.ProductType.SUBS)
    }

    private suspend fun handlePurchases(purchases: List<Purchase>) {
        val completed = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        // 7-day ad passes: credit the time first, then consume so the pass can be bought again.
        val passes = completed.filter { p -> p.products.any { it in ProductIds.consumables } }
        if (passes.isNotEmpty()) {
            settings.creditAdPasses(passes.map { it.purchaseToken }, clock())
            passes.forEach { purchase ->
                val params = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                client.consumeAsync(params) { _, _ -> }
            }
        }
        // Everything else must be acknowledged within 3 days or Play refunds it automatically.
        (completed - passes.toSet()).filter { !it.isAcknowledged }.forEach { purchase ->
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            client.acknowledgePurchase(params) { ackResult ->
                if (ackResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    _events.tryEmit(PurchaseEvent.Error("Purchase acknowledgement failed; it will be retried."))
                }
            }
        }
        activeSubscription = completed.firstOrNull { p -> p.products.any { it in ProductIds.subscriptions } }
        val records = (purchases - passes.toSet()).map { it.toRecord() }
        val reconciled = reconciler.onPlayResult(records, clock())
        base = reconciled.entitlements
        publish()
        _pending.value = purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }
        reconciled.cache?.let { settings.saveEntitlements(it) }
    }

    private suspend fun useCacheOffline() {
        val result = reconciler.onPlayUnavailable(settings.cachedEntitlements.first(), clock())
        base = result.entitlements
        publish()
    }

    private fun scheduleRetry() {
        if (retryJob?.isActive == true) return
        retryJob = scope.launch {
            delay(retryDelayMs)
            retryDelayMs = (retryDelayMs * 2).coerceAtMost(MAX_RETRY_MS)
            start()
        }
    }

    private fun Purchase.toRecord() = PurchaseRecord(
        productIds = products,
        status = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> PurchaseStatus.Purchased
            Purchase.PurchaseState.PENDING -> PurchaseStatus.Pending
            else -> PurchaseStatus.Unknown
        },
        acknowledged = isAcknowledged,
        purchaseToken = purchaseToken,
    )

    @Suppress("DEPRECATION")
    private fun ProductDetails.toOffers(): List<ProductOffer> {
        val subs = subscriptionOfferDetails
        if (subs == null) {
            return listOf(ProductOffer(productId, name, description, oneTimePurchaseOfferDetails?.formattedPrice))
        }
        // One offer per base plan; prefer the plain base-plan offer (no promo id) so the shown
        // price is the price the user keeps paying.
        return subs.groupBy { it.basePlanId }.map { (basePlan, offers) ->
            val offer = offers.firstOrNull { it.offerId == null } ?: offers.first()
            ProductOffer(
                productId = productId,
                title = name,
                description = description,
                formattedPrice = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice,
                basePlanId = basePlan,
                offerToken = offer.offerToken,
            )
        }
    }

    private fun describe(result: BillingResult): String = when (result.responseCode) {
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
        BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
        BillingClient.BillingResponseCode.NETWORK_ERROR,
        -> "Google Play is not reachable right now. Check your connection and try again."
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE ->
            "Google Play Billing is not available on this device or account."
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> "This item is not available right now."
        BillingClient.BillingResponseCode.DEVELOPER_ERROR -> "Purchase could not be started (configuration error)."
        else -> "Something went wrong with Google Play (${result.responseCode})."
    }

    private companion object {
        const val INITIAL_RETRY_MS = 1_000L
        const val MAX_RETRY_MS = 60_000L
    }
}
