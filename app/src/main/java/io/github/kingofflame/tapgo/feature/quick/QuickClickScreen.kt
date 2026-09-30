@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.quick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.automation.RunOptions
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.QuickSettings
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.ui.ActionText
import io.github.kingofflame.tapgo.ui.components.Bullet
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.rememberAutomationLauncher
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val intervalPresets = listOf(100L, 250L, 500L, 1_000L, 2_000L, 5_000L)
private val repeatPresets = listOf(0, 10, 50, 100, 500)

@Composable
fun QuickClickScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val openSession = rememberAutomationLauncher(nav)
    var quick by remember { mutableStateOf(QuickSettings()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        container?.settingsRepository?.current()?.let { quick = it.quick }
        loaded = true
    }

    Scaffold(
        topBar = { TapGoTopBar("Quick Auto Click", onBack = { nav.popBackStack() }) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    enabled = loaded,
                    onClick = {
                        scope.launch {
                            val repo = container?.settingsRepository ?: return@launch
                            repo.setQuickSettings(quick)
                            val s = repo.current()
                            openSession(SessionRequest.Quick(quick.sanitized(), emptyList(), RunOptions(s.maxRunMinutes, s.stopOnScreenOff)))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = Spacing.gutter, vertical = Spacing.md)
                        .heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text("  Show floating controls")
                }
            }
        },
    ) { padding ->
        QuickSettingsContent(quick, onChange = { quick = it }, modifier = Modifier.padding(padding))
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSettingsContent(quick: QuickSettings, onChange: (QuickSettings) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
    ) {
        TapGoCard {
            Text("Tap interval", style = MaterialTheme.typography.titleMedium)
            Text(
                "Time between one target and the next: ${ActionText.ms(quick.intervalMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                intervalPresets.forEach { ms ->
                    FilterChip(
                        selected = quick.intervalMs == ms,
                        onClick = { onChange(quick.copy(intervalMs = ms)) },
                        label = { Text(ActionText.ms(ms)) },
                    )
                }
            }
            // Logarithmic slider from the minimum interval to 10 s.
            val min = Limits.MIN_QUICK_INTERVAL_MS.toFloat()
            val max = 10_000f
            val pos = (kotlin.math.ln(quick.intervalMs.coerceIn(min.toLong(), max.toLong()) / min) / kotlin.math.ln(max / min)).toFloat()
            Slider(
                value = pos,
                onValueChange = { v ->
                    val ms = (min * Math.pow((max / min).toDouble(), v.toDouble())).roundToInt().toLong()
                    onChange(quick.copy(intervalMs = (ms / 10) * 10))
                },
                modifier = Modifier.semantics { contentDescription = "Tap interval" },
            )
            Text(
                "Minimum ${Limits.MIN_QUICK_INTERVAL_MS} ms. TapGo always leaves at least " +
                    "${Limits.MIN_GAP_BETWEEN_GESTURES_MS} ms between gestures.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionHeader("Repeat")
        TapGoCard {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val untilStopped = quick.repeat == Repeat.UntilStopped
                SegmentedButton(
                    selected = untilStopped,
                    onClick = { onChange(quick.copy(repeat = Repeat.UntilStopped)) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Until I stop") }
                SegmentedButton(
                    selected = !untilStopped,
                    onClick = { if (untilStopped) onChange(quick.copy(repeat = Repeat.Times(50))) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Fixed rounds") }
            }
            val times = quick.repeat as? Repeat.Times
            if (times != null) {
                Spacer(Modifier.height(Spacing.md))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    repeatPresets.filter { it > 0 }.forEach { n ->
                        FilterChip(
                            selected = times.count == n,
                            onClick = { onChange(quick.copy(repeat = Repeat.Times(n))) },
                            label = { Text("$n rounds") },
                        )
                    }
                }
            }
        }

        SectionHeader("Tap length")
        TapGoCard {
            Text("Each tap is held for ${ActionText.ms(quick.tapDurationMs)}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = quick.tapDurationMs.toFloat(),
                onValueChange = { onChange(quick.copy(tapDurationMs = it.roundToInt().toLong())) },
                valueRange = Limits.MIN_TAP_DURATION_MS.toFloat()..300f,
                modifier = Modifier.semantics { contentDescription = "Tap length" },
            )
        }

        SectionHeader("How it works")
        Bullet("TapGo steps aside and shows floating controls over your screen.")
        Bullet("Drag the numbered target where you want to tap. Add more taps or a swipe with + buttons.")
        Bullet("Tap a target to enable or disable it. Press ▶ to start, ■ to stop.")
        Bullet("Use the save button to keep this setup as a workflow.")
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Preview(name = "Quick settings", heightDp = 900)
@Composable
private fun QuickPreview() {
    TapGoTheme { Surface { QuickSettingsContent(QuickSettings(repeat = Repeat.Times(50)), onChange = {}) } }
}
