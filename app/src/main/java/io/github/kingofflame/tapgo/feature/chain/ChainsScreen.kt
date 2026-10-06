@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.chain

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.chain.Chain
import io.github.kingofflame.tapgo.core.chain.Chains
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.ui.WorkflowText
import io.github.kingofflame.tapgo.ui.components.EmptyState
import io.github.kingofflame.tapgo.ui.components.LockedFeatureScreen
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.components.UpgradeDialog
import io.github.kingofflame.tapgo.ui.navigation.Routes
import io.github.kingofflame.tapgo.ui.rememberChainRunner
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Saved workflow chains. Needs TapGo Pro or higher. */
@Composable
fun ChainsScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val chains by remember(container) { container?.chains?.chains ?: flowOf(emptyList()) }.collectAsStateWithLifecycle(emptyList())
    val workflows by remember(container) { container?.workflowRepository?.workflows ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    var upgrade by remember { mutableStateOf<Capability?>(null) }
    val runChain = rememberChainRunner(nav) { upgrade = it.maxByOrNull { c -> c.tier } }
    val unlocked = FeatureGate.has(entitlements, Capability.WorkflowChaining)
    val byId = workflows.associateBy { it.id }

    Scaffold(
        topBar = { TapGoTopBar("Workflow chains", onBack = { nav.popBackStack() }) },
        floatingActionButton = {
            if (unlocked && workflows.isNotEmpty() && chains.size < Chains.MAX_CHAINS) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate(Routes.chainEditor()) },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("New chain") },
                )
            }
        },
    ) { padding ->
        when {
            !unlocked -> LockedFeatureScreen(
                capability = Capability.WorkflowChaining,
                icon = Icons.Rounded.Link,
                onUpgrade = { nav.navigate(Routes.PRO) },
                modifier = Modifier.padding(padding),
                points = listOf(
                    "Run saved workflows one after another",
                    "Delays between them and per-workflow repeats",
                    "Repeat the whole chain, with “run until” rules",
                    "Choose: stop the chain or skip & continue when one fails",
                ),
            )
            workflows.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Link,
                title = "Save some workflows first",
                message = "A chain runs saved workflows in order. Build and save two or more, then come back.",
                modifier = Modifier.padding(padding),
            )
            chains.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Link,
                title = "No chains yet",
                message = "Morning task → wait 5 s → workflow B → wait 2 s → workflow C. Tap “New chain” to build one.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(chains, key = { it.id }) { chain ->
                    ChainCard(chain, byId, onOpen = { nav.navigate(Routes.chainEditor(chain.id)) }, onRun = { runChain(chain) })
                }
            }
        }
    }
    upgrade?.let { UpgradeDialog(it, onDismiss = { upgrade = null }, onSeePlans = { upgrade = null; nav.navigate(Routes.PRO) }) }
}

@Composable
private fun ChainCard(chain: Chain, workflows: Map<String, Workflow>, onOpen: () -> Unit, onRun: () -> Unit) {
    val issues = Chains.validate(chain, workflows)
    TapGoCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(chain.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    chain.items.joinToString(" → ") { workflows[it.workflowId]?.name ?: "(deleted)" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${chain.items.size} workflows · ${WorkflowText.repeat(chain.repeat)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (issues.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                if (issues.isNotEmpty()) {
                    Text(issues.first(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2)
                }
            }
            FilledTonalButton(onClick = onRun, enabled = issues.isEmpty(), modifier = Modifier.heightIn(min = Spacing.touchTarget)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Text("Run")
            }
        }
    }
}
