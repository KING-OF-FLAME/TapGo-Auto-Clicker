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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.findActivity
import io.github.kingofflame.tapgo.ui.theme.BrandColors
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.flow.MutableStateFlow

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

    fun buy(productId: String) {
        val activity = context.findActivity() ?: return
        if (container?.billing?.launchPurchase(activity, productId) != true) {
            container?.billing?.refresh()
        }
    }

    Scaffold(
        topBar = { TapGoTopBar("TapGo Pro", onBack = onBack) },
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

@Composable
fun ProContent(
    entitlements: Entitlements,
    products: Map<String, ProductOffer>,
    status: BillingStatus,
    pending: Boolean,
    onBuy: (String) -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                    if (entitlements.pro) "You have TapGo Pro" else "Build without limits",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "One-time purchases. No subscription, no account.",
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

        SectionHeader("Compare")
        ComparisonTable()

        SectionHeader("Unlock")
        ProductCard(
            title = "Pro Lifetime",
            body = "Unlimited workflows, section loops, double taps, import/export — and no ads.",
            offer = products[ProductIds.PRO_LIFETIME],
            owned = entitlements.pro,
            highlighted = true,
            status = status,
            onBuy = { onBuy(ProductIds.PRO_LIFETIME) },
        )
        ProductCard(
            title = "Remove Ads Lifetime",
            body = "Keep the free features and remove all ads. Does not include Pro features.",
            offer = products[ProductIds.REMOVE_ADS_LIFETIME],
            owned = entitlements.removeAds || entitlements.pro,
            highlighted = false,
            status = status,
            onBuy = { onBuy(ProductIds.REMOVE_ADS_LIFETIME) },
        )

        if (status is BillingStatus.Unavailable) {
            Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = onRestore, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Restore purchases") }
        Text(
            "Payments are processed by Google Play. Purchases are tied to your Google account and restore automatically " +
                "on reinstall. Refunds follow Google Play's policies.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Spacing.xl))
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
    val rows = listOf(
        Triple("Tap, multi-tap, swipe, hold, wait", true, true),
        Triple("Quick Auto Click controls", true, true),
        Triple("Repeat whole workflow", true, true),
        Triple("Saved workflows", "3", "Unlimited"),
        Triple("Section loops & double tap", false, true),
        Triple("Import / export workflows", false, true),
        Triple("Ads", "Yes", "None"),
    )
    TapGoCard {
        Row {
            Text("", Modifier.weight(1.6f))
            Text("Free", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            Text("Pro", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        rows.forEach { (label, free, pro) ->
            Row(Modifier.padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1.6f), style = MaterialTheme.typography.bodyMedium)
                Cell(free, Modifier.weight(1f))
                Cell(pro, Modifier.weight(1f))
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


@Preview(name = "Paywall", heightDp = 1400)
@Composable
private fun ProPreview() {
    TapGoTheme {
        Surface {
            ProContent(
                entitlements = Entitlements.Free,
                products = mapOf(
                    ProductIds.PRO_LIFETIME to ProductOffer(ProductIds.PRO_LIFETIME, "Pro", "", "₹149.00"),
                    ProductIds.REMOVE_ADS_LIFETIME to ProductOffer(ProductIds.REMOVE_ADS_LIFETIME, "Remove ads", "", "₹49.00"),
                ),
                status = BillingStatus.Ready, pending = false, onBuy = {}, onRestore = {},
            )
        }
    }
}
