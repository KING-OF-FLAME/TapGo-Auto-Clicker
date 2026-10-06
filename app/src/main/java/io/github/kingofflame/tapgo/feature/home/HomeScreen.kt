@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.ads.NativeAdCard
import io.github.kingofflame.tapgo.automation.AccessibilityStatus
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.data.settings.AppSettings
import io.github.kingofflame.tapgo.ui.WorkflowText
import io.github.kingofflame.tapgo.ui.components.ActionTile
import io.github.kingofflame.tapgo.ui.components.PlanBadge
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.StatusPill
import io.github.kingofflame.tapgo.ui.components.StatusTone
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.UpgradeDialog
import io.github.kingofflame.tapgo.ui.navigation.Routes
import io.github.kingofflame.tapgo.ui.rememberAutomationLauncher
import io.github.kingofflame.tapgo.ui.rememberWorkflowRunner
import io.github.kingofflame.tapgo.ui.theme.BrandColors
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

@Composable
fun HomeScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val settings by (container?.settingsRepository?.settings ?: flowOf(AppSettings())).collectAsStateWithLifecycle(AppSettings())
    val workflows by (container?.workflowRepository?.workflows ?: flowOf(emptyList())).collectAsStateWithLifecycle(emptyList())
    val runState by (container?.automationBridge?.runState ?: MutableStateFlow(RunState.Idle)).collectAsStateWithLifecycle()
    val connected by (container?.automationBridge?.serviceConnected ?: MutableStateFlow(false)).collectAsStateWithLifecycle()
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    var serviceEnabled by remember { mutableStateOf(AccessibilityStatus.isEnabled(context)) }
    LifecycleResumeEffect(Unit) {
        serviceEnabled = AccessibilityStatus.isEnabled(context)
        onPauseOrDispose { }
    }
    var upgradeFor by remember { mutableStateOf<Capability?>(null) }
    val runWorkflow = rememberWorkflowRunner(nav) { missing -> upgradeFor = missing.maxByOrNull { it.tier } }
    val openSession = rememberAutomationLauncher(nav)

    HomeContent(
        ready = settings.disclosureAccepted && serviceEnabled && connected,
        consentGiven = settings.disclosureAccepted,
        pro = entitlements.plus,
        runState = runState,
        recent = workflows.take(3),
        onQuick = { nav.navigate(Routes.QUICK) },
        onBuild = { nav.navigate(Routes.editor()) },
        onSetup = { nav.navigate(if (settings.disclosureAccepted) Routes.HELP else Routes.DISCLOSURE) },
        onRun = runWorkflow,
        onOpen = { nav.navigate(Routes.editor(it.id)) },
        onSeeAll = { nav.navigate(Routes.WORKFLOWS) },
        onStop = { container?.automationBridge?.stopEverything() },
        onPro = { nav.navigate(Routes.PRO) },
        onWatchMe = {
            if (FeatureGate.has(entitlements, Capability.WatchMe)) openSession(SessionRequest.Record) else upgradeFor = Capability.WatchMe
        },
        onSchedules = { nav.navigate(Routes.SCHEDULES) },
        onHistory = { nav.navigate(Routes.HISTORY) },
        onChains = { nav.navigate(Routes.CHAINS) },
        tier = entitlements.tier,
    )

    upgradeFor?.let { capability ->
        UpgradeDialog(capability, onDismiss = { upgradeFor = null }, onSeePlans = { upgradeFor = null; nav.navigate(Routes.PRO) })
    }
}

@Composable
fun HomeContent(
    ready: Boolean,
    consentGiven: Boolean,
    pro: Boolean,
    runState: RunState,
    recent: List<Workflow>,
    onQuick: () -> Unit,
    onBuild: () -> Unit,
    onSetup: () -> Unit,
    onRun: (Workflow) -> Unit,
    onOpen: (Workflow) -> Unit,
    onSeeAll: () -> Unit,
    onStop: () -> Unit,
    onPro: () -> Unit,
    onWatchMe: () -> Unit = {},
    onSchedules: () -> Unit = {},
    onHistory: () -> Unit = {},
    onChains: () -> Unit = {},
    tier: Tier = Tier.Free,
) {
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TapGo", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                    Text(
                        "Auto clicker & gesture workflows",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!pro) {
                    IconButton(onClick = onPro) {
                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = "TapGo Pro", tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
            Spacer(Modifier.height(Spacing.md))
            StatusPill(
                text = when {
                    runState is RunState.Active && runState.paused -> "Paused"
                    runState is RunState.Active -> "Automation running"
                    ready -> "Ready to automate"
                    else -> "Setup needed"
                },
                tone = when {
                    runState is RunState.Active -> StatusTone.Active
                    ready -> StatusTone.Positive
                    else -> StatusTone.Warning
                },
            )
        }

        if (runState is RunState.Active) {
            item { RunningCard(runState, onStop) }
        }

        if (!ready) {
            item {
                TapGoCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                    Text("Finish setup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (consentGiven) {
                            "Turn on “TapGo gestures” in Accessibility settings so TapGo can perform your taps."
                        } else {
                            "Read how TapGo uses the Accessibility permission, then turn it on."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(Spacing.md))
                    Button(onClick = onSetup, modifier = Modifier.heightIn(min = Spacing.touchTarget)) {
                        Text(if (consentGiven) "Turn on" else "Review & continue")
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                ActionTile(
                    title = "Quick Auto Click",
                    subtitle = "Drop targets, press play",
                    icon = Icons.Rounded.TouchApp,
                    gradient = listOf(BrandColors.Flame, BrandColors.Ember),
                    onClick = onQuick,
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    title = "Build Workflow",
                    subtitle = "Taps, swipes, holds & waits",
                    icon = Icons.Rounded.ViewTimeline,
                    gradient = listOf(BrandColors.Violet, androidx.compose.ui.graphics.Color(0xFF4B2FD1)),
                    onClick = onBuild,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            SectionHeader("Power tools")
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ToolCard("Watch Me", "Do it once, TapGo repeats it", Icons.Rounded.FiberManualRecord, Tier.Max, tier, onWatchMe, Modifier.weight(1f))
                    ToolCard("Chains", "Workflows in sequence", Icons.Rounded.Link, Tier.Pro, tier, onChains, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ToolCard("Schedule", "Start at a set time", Icons.Rounded.Schedule, Tier.Pro, tier, onSchedules, Modifier.weight(1f))
                    ToolCard("History", "Every run, logged", Icons.Rounded.History, Tier.Plus, tier, onHistory, Modifier.weight(1f))
                }
            }
        }

        item {
            SectionHeader("Recent workflows") {
                if (recent.isNotEmpty()) TextButton(onClick = onSeeAll) { Text("See all") }
            }
        }
        if (recent.isEmpty()) {
            item {
                TapGoCard {
                    Text("No saved workflows yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Build one from taps, swipes and waits, or save a Quick Auto Click session from the floating controls.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(recent, key = { it.id }) { wf ->
                TapGoCard(onClick = { onOpen(wf) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(wf.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(
                                WorkflowText.summary(wf),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(onClick = { onRun(wf) }, modifier = Modifier.heightIn(min = Spacing.touchTarget)) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(Spacing.xs))
                            Text("Run")
                        }
                    }
                }
            }
        }
        item { NativeAdCard(AdSurface.Home) }
    }
}

@Composable
private fun RunningCard(state: RunState.Active, onStop: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.inverseSurface, shape = MaterialTheme.shapes.large) {
        Row(Modifier.fillMaxWidth().padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.workflowName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.inverseOnSurface)
                Text(
                    buildString {
                        append(if (state.paused) "Paused" else "Running")
                        append(" · cycle ${state.cycle}")
                        state.totalCycles?.let { append(" of $it") }
                        append(" · ${state.gesturesPerformed} gestures")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.8f),
                )
            }
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = BrandColors.Danger),
                modifier = Modifier.heightIn(min = Spacing.touchTarget),
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null)
                Spacer(Modifier.width(Spacing.xs))
                Text("Stop")
            }
        }
    }
}


@Preview(name = "Home – setup needed", widthDp = 390, heightDp = 844)
@Composable
private fun HomePreview() {
    TapGoTheme {
        Surface {
            HomeContent(
                ready = false, consentGiven = false, pro = false, runState = RunState.Idle,
                recent = PreviewData.workflows, onQuick = {}, onBuild = {}, onSetup = {}, onRun = {}, onOpen = {},
                onSeeAll = {}, onStop = {}, onPro = {},
            )
        }
    }
}

@Preview(name = "Home – running (dark)", widthDp = 390, heightDp = 844, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeRunningPreview() {
    TapGoTheme {
        Surface {
            HomeContent(
                ready = true, consentGiven = true, pro = true,
                runState = RunState.Active("Daily check-in", false, 3, 10, 1, 42),
                recent = PreviewData.workflows, onQuick = {}, onBuild = {}, onSetup = {}, onRun = {}, onOpen = {},
                onSeeAll = {}, onStop = {}, onPro = {},
            )
        }
    }
}

@Composable
private fun ToolCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    plan: Tier,
    current: Tier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TapGoCard(onClick = onClick, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.weight(1f))
            if (current < plan) PlanBadge(plan)
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}
