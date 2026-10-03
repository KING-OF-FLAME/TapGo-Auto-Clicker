@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.billing.BillingStatus
import io.github.kingofflame.tapgo.billing.ProductOffer
import io.github.kingofflame.tapgo.billing.PurchaseEvent
import io.github.kingofflame.tapgo.billing.offerKey
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.findActivity
import io.github.kingofflame.tapgo.ui.theme.BrandColors
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** How a plan is paid for. */
enum class BillingPeriod(val label: String) { Monthly("Monthly"), Yearly("Yearly"), Lifetime("Lifetime") }

/** Transparent paywall: prices come from Google Play; no timers, no pre-selected upsells. No ads here. */
@Composable
fun ProScreen(onBack: (() -> Unit)?) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val products by (container?.billing?.products ?: MutableStateFlow(emptyMap())).collectAsStateWithLifecycle()
    val status by (container?.billing?.status ?: MutableStateFlow<BillingStatus>(BillingStatus.Connecting)).collectAsStateWithLifecycle()
    val pending by (container?.billing?.hasPendingPurchase ?: MutableStateFlow(false)).collectAsStateWithLifecycle()

    LaunchedEffect(container) {
        container?.billing?.refresh()
        container?.billing?.events?.collect { event ->
            snackbar.showSnackbar(
                when (event) {
                    is PurchaseEvent.Purchased -> "Thank you! Your purchase is active."
                    PurchaseEvent.Pending -> "Payment pending. Your unlock activates once Google Play confirms it."
                    PurchaseEvent.Cancelled -> "Purchase cancelled."
                    PurchaseEvent.AlreadyOwned -> "You already own this. Restoring…"
                    is PurchaseEvent.Error -> event.message
                },
            )
        }
    }

    fun buy(productId: String, basePlanId: String?) {
        val activity = context.findActivity() ?: return
        if (container?.billing?.launchPurchase(activity, productId, basePlanId) != true) {
            container?.billing?.refresh()
        }
    }

    Scaffold(
        topBar = { TapGoTopBar("TapGo plans", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        ProContent(
            entitlements = entitlements,
            products = products,
            status = status,
            pending = pending,
            onBuy = ::buy,
            onRestore = { container?.billing?.refresh() },
            modifier = Modifier.padding(padding),
        )
    }
}

private data class PlanInfo(val tier: Tier, val tagline: String, val features: List<String>)

private val plans = listOf(
    PlanInfo(
        Tier.Plus, "Everything free, minus the limits",
        listOf("No ads", "Unlimited saved workflows", "Double tap", "Run history"),
    ),
    PlanInfo(
        Tier.Pro, "For serious automation",
        listOf("Everything in Plus", "Section loops", "Multi-finger tap", "Scheduled start", "Import / export"),
    ),
    PlanInfo(
        Tier.Max, "Record once, repeat anytime",
        listOf("Everything in Pro", "Watch Me recorder", "Runs up to 24 hours"),
    ),
)

@Composable
fun ProContent(
    entitlements: Entitlements,
    products: Map<String, ProductOffer>,
    status: BillingStatus,
    pending: Boolean,
    onBuy: (productId: String, basePlanId: String?) -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var period by rememberSaveable { mutableStateOf(BillingPeriod.Lifetime) }
    val uriHandler = LocalUriHandler.current
    val packageName = LocalContext.current.packageName
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.gutter, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Brush.linearGradient(listOf(BrandColors.Violet, BrandColors.Flame)))
                .padding(Spacing.xl),
        ) {
            Column {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(Spacing.md))
                Text(
                    if (entitlements.tier == Tier.Free) "Build without limits" else "You have TapGo ${entitlements.tier.name}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "Pay monthly, yearly, or once for life. No account needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
        }

        if (pending) {
            TapGoCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                Text("A payment is pending", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Your unlock activates automatically once Google Play confirms the payment.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        SectionHeader("Choose a plan")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            BillingPeriod.entries.forEachIndexed { i, p ->
                SegmentedButton(
                    selected = period == p,
                    onClick = { period = p },
                    shape = SegmentedButtonDefaults.itemShape(i, BillingPeriod.entries.size),
                ) { Text(p.label) }
            }
        }
        plans.forEach { plan ->
            val (productId, basePlan) = when (period) {
                BillingPeriod.Lifetime -> ProductIds.lifetimeFor(plan.tier)!! to null
                BillingPeriod.Monthly -> ProductIds.subscriptionFor(plan.tier)!! to ProductIds.BASE_PLAN_MONTHLY
                BillingPeriod.Yearly -> ProductIds.subscriptionFor(plan.tier)!! to ProductIds.BASE_PLAN_YEARLY
            }
            PlanCard(
                plan = plan,
                period = period,
                offer = products[offerKey(productId, basePlan)],
                owned = entitlements.tier >= plan.tier,
                highlighted = plan.tier == Tier.Pro,
                status = status,
                onBuy = { onBuy(productId, basePlan) },
            )
        }

        SectionHeader("Just remove ads")
        ProductCard(
            title = "Ad-free for 7 days",
            body = if (entitlements.adPassActive()) {
                "Ads are off until ${formatDate(entitlements.adPassUntilMs)}. Buying again adds 7 more days."
            } else {
                "A one-time pass. Doesn't renew and doesn't include plan features."
            },
            offer = products[ProductIds.AD_PASS_7_DAYS],
            owned = false,
            highlighted = false,
            status = status,
            onBuy = { onBuy(ProductIds.AD_PASS_7_DAYS, null) },
        )
        ProductCard(
            title = "Remove Ads forever",
            body = "Keep the free features and remove all ads for good. Doesn't include plan features.",
            offer = products[ProductIds.REMOVE_ADS_LIFETIME],
            owned = entitlements.removeAds || entitlements.plus,
            highlighted = false,
            status = status,
            onBuy = { onBuy(ProductIds.REMOVE_ADS_LIFETIME, null) },
        )

        SectionHeader("Compare")
        ComparisonTable()

        if (status is BillingStatus.Unavailable) {
            Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = onRestore, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Restore purchases") }
        TextButton(
            onClick = {
                uriHandler.openUri("https://play.google.com/store/account/subscriptions?package=$packageName")
            },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) { Text("Manage or cancel subscription") }
        Text(
            "Payments are processed by Google Play. Monthly and yearly plans renew automatically until you cancel " +
                "in Google Play; cancel any time and keep access until the end of the period you paid for. Lifetime " +
                "unlocks are paid once. Purchases are tied to your Google account and restore automatically on " +
                "reinstall. Refunds follow Google Play's policies.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Spacing.xl))
    }
}

private fun formatDate(ms: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(ms))

@Composable
private fun PlanCard(
    plan: PlanInfo,
    period: BillingPeriod,
    offer: ProductOffer?,
    owned: Boolean,
    highlighted: Boolean,
    status: BillingStatus,
    onBuy: () -> Unit,
) {
    TapGoCard(
        container = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("TapGo ${plan.tier.name}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (highlighted) Text("Most popular", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
        Text(plan.tagline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        plan.features.forEach { feature ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Spacing.xxs)) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = BrandColors.Success, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.sm))
                Text(feature, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(Spacing.md))
        when {
            owned -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = BrandColors.Success)
                Spacer(Modifier.width(Spacing.xs))
                Text("Included in your plan", style = MaterialTheme.typography.titleMedium, color = BrandColors.Success)
            }
            offer?.formattedPrice != null -> {
                val label = when (period) {
                    BillingPeriod.Monthly -> "${offer.formattedPrice} / month"
                    BillingPeriod.Yearly -> "${offer.formattedPrice} / year"
                    BillingPeriod.Lifetime -> "${offer.formattedPrice} once"
                }
                if (highlighted) {
                    Button(onClick = onBuy, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) { Text(label) }
                } else {
                    OutlinedButton(onClick = onBuy, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) { Text(label) }
                }
            }
            else -> Text(
                if (status is BillingStatus.Connecting) "Loading price from Google Play…" else "Price unavailable right now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProductCard(
    title: String,
    body: String,
    offer: ProductOffer?,
    owned: Boolean,
    highlighted: Boolean,
    status: BillingStatus,
    onBuy: () -> Unit,
) {
    TapGoCard(
        container = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Spacing.md))
        when {
            owned -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = BrandColors.Success)
                Spacer(Modifier.width(Spacing.xs))
                Text("Owned", style = MaterialTheme.typography.titleMedium, color = BrandColors.Success)
            }
            offer?.formattedPrice != null -> {
                val label = "Buy for ${offer.formattedPrice}"
                if (highlighted) {
                    Button(onClick = onBuy, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) { Text(label) }
                } else {
                    OutlinedButton(onClick = onBuy, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) { Text(label) }
                }
            }
            else -> Text(
                if (status is BillingStatus.Connecting) "Loading price from Google Play…" else "Price unavailable right now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ComparisonTable() {
    data class Row4(val label: String, val free: Any, val plus: Any, val pro: Any, val max: Any)
    val rows = listOf(
        Row4("Tap, swipe, scroll, hold, wait", true, true, true, true),
        Row4("Quick Auto Click", true, true, true, true),
        Row4("Saved workflows", "${FeatureGate.FREE_MAX_SAVED_WORKFLOWS}", "∞", "∞", "∞"),
        Row4("Ads", "Yes", "No", "No", "No"),
        Row4("Double tap · run history", false, true, true, true),
        Row4("Loops · multi-finger tap", false, false, true, true),
        Row4("Scheduled start · import/export", false, false, true, true),
        Row4("Watch Me recorder", false, false, false, true),
        Row4("Longest run", "8 h", "8 h", "8 h", "24 h"),
    )
    TapGoCard {
        Row {
            Text("", Modifier.weight(2f))
            listOf("Free", "Plus", "Pro", "Max").forEach {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
        rows.forEach { r ->
            Row(Modifier.padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(r.label, Modifier.weight(2f), style = MaterialTheme.typography.bodySmall)
                Cell(r.free, Modifier.weight(1f))
                Cell(r.plus, Modifier.weight(1f))
                Cell(r.pro, Modifier.weight(1f))
                Cell(r.max, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Cell(value: Any, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when (value) {
            true -> Icon(Icons.Rounded.Check, contentDescription = "Included", tint = BrandColors.Success)
            false -> Icon(Icons.Rounded.Remove, contentDescription = "Not included", tint = MaterialTheme.colorScheme.outline)
            else -> Text(value.toString(), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}


@Preview(name = "Paywall", heightDp = 2200)
@Composable
private fun ProPreview() {
    TapGoTheme {
        Surface {
            ProContent(
                entitlements = Entitlements.Free,
                products = mapOf(
                    ProductIds.PLUS_LIFETIME to ProductOffer(ProductIds.PLUS_LIFETIME, "Plus", "", "₹49.00"),
                    ProductIds.PRO_LIFETIME to ProductOffer(ProductIds.PRO_LIFETIME, "Pro", "", "₹99.00"),
                    ProductIds.MAX_LIFETIME to ProductOffer(ProductIds.MAX_LIFETIME, "Max", "", "₹149.00"),
                    ProductIds.AD_PASS_7_DAYS to ProductOffer(ProductIds.AD_PASS_7_DAYS, "Ad pass", "", "₹10.00"),
                    ProductIds.REMOVE_ADS_LIFETIME to ProductOffer(ProductIds.REMOVE_ADS_LIFETIME, "Remove ads", "", "₹49.00"),
                ),
                status = BillingStatus.Ready, pending = false, onBuy = { _, _ -> }, onRestore = {},
            )
        }
    }
}
