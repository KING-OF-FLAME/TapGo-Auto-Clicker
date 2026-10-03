package io.github.kingofflame.tapgo.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import io.github.kingofflame.tapgo.BuildConfig
import io.github.kingofflame.tapgo.core.billing.EntitlementReconciler
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.core.billing.PurchaseRecord
import io.github.kingofflame.tapgo.core.billing.PurchaseStatus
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

/** Localized product info as returned by Google Play. Prices are never hard-coded. */
data class ProductOffer(val productId: String, val title: String, val description: String, val formattedPrice: String?)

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
    data class Error(val message: String) : PurchaseEvent
}

/**
 * Google Play Billing for the two one-time products. Entitlements are cached locally for offline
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

    /** Debug (test APK) builds unlock Pro so every feature can be tried without paying. Never in release. */
    private fun withDebugUnlock(e: Entitlements): Entitlements =
        if (BuildConfig.DEBUG_UNLOCK_PRO) e.copy(pro = true) else e

    private val _products = MutableStateFlow<Map<String, ProductOffer>>(emptyMap())
    val products: StateFlow<Map<String, ProductOffer>> = _products.asStateFlow()

    private val _status = MutableStateFlow<BillingStatus>(BillingStatus.Connecting)
    val status: StateFlow<BillingStatus> = _status.asStateFlow()

    private val _pending = MutableStateFlow(false)
    val hasPendingPurchase: StateFlow<Boolean> = _pending.asStateFlow()

    private val _events = MutableSharedFlow<PurchaseEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PurchaseEvent> = _events.asSharedFlow()

    private var details: Map<String, ProductDetails> = emptyMap()
    private var retryDelayMs = INITIAL_RETRY_MS
    private var retryJob: Job? = null

    init {
        // Offline-first: show cached entitlements immediately.
        scope.launch {
            settings.cachedEntitlements.first()?.let { _entitlements.value = withDebugUnlock(it.entitlements) }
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

    /** Returns false if the product details are not loaded yet. */
    fun launchPurchase(activity: Activity, productId: String): Boolean {
        val productDetails = details[productId] ?: return false
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(productDetails).build()),
            )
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

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        scope.launch {
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    purchases.orEmpty().forEach { purchase ->
                        when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED ->
                                purchase.products.forEach { _events.tryEmit(PurchaseEvent.Purchased(it)) }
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
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                ProductIds.all.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                },
            )
            .build()
        client.queryProductDetailsAsync(params) { result, queryResult ->
            scope.launch {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val list = queryResult.productDetailsList
                    details = list.associateBy { it.productId }
                    _products.value = list.associate { it.productId to it.toOffer() }
                }
            }
        }
    }

    private fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            scope.launch {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    handlePurchases(purchases)
                } else {
                    useCacheOffline()
                }
            }
        }
    }

    private suspend fun handlePurchases(purchases: List<Purchase>) {
        val records = purchases.map { it.toRecord() }
        // Acknowledge within 3 days or Play refunds automatically.
        purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach { purchase ->
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            client.acknowledgePurchase(params) { ackResult ->
                if (ackResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    _events.tryEmit(PurchaseEvent.Error("Purchase acknowledgement failed; it will be retried."))
                }
            }
        }
        val reconciled = reconciler.onPlayResult(records, clock())
        _entitlements.value = withDebugUnlock(reconciled.entitlements)
        _pending.value = records.any { it.status == PurchaseStatus.Pending }
        reconciled.cache?.let { settings.saveEntitlements(it) }
    }

    private suspend fun useCacheOffline() {
        val result = reconciler.onPlayUnavailable(settings.cachedEntitlements.first(), clock())
        _entitlements.value = withDebugUnlock(result.entitlements)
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
    private fun ProductDetails.toOffer() = ProductOffer(
        productId = productId,
        title = name,
        description = description,
        formattedPrice = oneTimePurchaseOfferDetails?.formattedPrice,
    )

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
