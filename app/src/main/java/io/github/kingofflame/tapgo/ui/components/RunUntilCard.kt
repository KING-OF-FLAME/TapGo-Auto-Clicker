@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.kingofflame.tapgo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.core.stop.StopConditions
import io.github.kingofflame.tapgo.ui.theme.Spacing

/**
 * "Run until" editor shared by workflows and chains. Each rule kind can be used once; the run stops
 * as soon as any rule is met. Rules the plan doesn't include are offered with their plan badge and
 * open the upgrade path instead of looking disabled.
 */
@Composable
fun RunUntilCard(
    rules: List<StopCondition>,
    entitlements: Entitlements,
    onChange: (List<StopCondition>) -> Unit,
    onUpgrade: (Capability) -> Unit,
    cycleWord: String = "cycles",
) {
    var pickTime by remember { mutableStateOf(false) }
    SectionHeader("Run until")
    TapGoCard {
        if (rules.isEmpty()) {
            Text(
                "No stop rules — the run follows the repeat setting above. The max run time from Settings always applies.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                if (rules.size == 1) "Stops when this is reached:" else "Stops as soon as ANY of these is reached:",
                style = MaterialTheme.typography.bodyMedium,
            )
            rules.forEach { rule ->
                RuleRow(rule, cycleWord, onUpdate = { new -> onChange(rules.map { if (it === rule) new else it }) }) {
                    onChange(rules - rule)
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            fun add(rule: StopCondition) {
                val next = rules + rule
                val needed = FeatureGate.capabilityFor(next)
                if (needed != null && !FeatureGate.has(entitlements, needed)) onUpgrade(needed) else onChange(next)
            }
            if (rules.none { it is StopCondition.Cycles }) {
                RuleChip("After N $cycleWord", Icons.Rounded.Repeat, rules + StopCondition.Cycles(50), entitlements) { add(StopCondition.Cycles(50)) }
            }
            if (rules.none { it is StopCondition.Elapsed }) {
                RuleChip("After a duration", Icons.Rounded.Timer, rules + StopCondition.Elapsed(30), entitlements) { add(StopCondition.Elapsed(30)) }
            }
            if (rules.none { it is StopCondition.AtClockTime }) {
                RuleChip("At a time", Icons.Rounded.Schedule, rules + StopCondition.AtClockTime(22, 0), entitlements) {
                    val needed = FeatureGate.capabilityFor(rules + StopCondition.AtClockTime(22, 0))
                    if (needed != null && !FeatureGate.has(entitlements, needed)) onUpgrade(needed) else pickTime = true
                }
            }
            if (rules.none { it is StopCondition.BatteryBelow }) {
                RuleChip("Battery low", Icons.Rounded.BatteryAlert, rules + StopCondition.BatteryBelow(20), entitlements) {
                    add(StopCondition.BatteryBelow(20))
                }
            }
        }
    }
    if (pickTime) {
        val state = rememberTimePickerState(initialHour = 22, initialMinute = 0)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Stop at") },
            text = { TimeInput(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    pickTime = false
                    onChange(rules.filterNot { it is StopCondition.AtClockTime } + StopCondition.AtClockTime(state.hour, state.minute))
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RuleChip(label: String, icon: ImageVector, after: List<StopCondition>, entitlements: Entitlements, onClick: () -> Unit) {
    val needed = FeatureGate.capabilityFor(after)?.takeUnless { FeatureGate.has(entitlements, it) }
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
        trailingIcon = needed?.let { { PlanBadge(it.tier) } },
        modifier = Modifier.heightIn(min = Spacing.touchTarget),
    )
}

@Composable
private fun RuleRow(rule: StopCondition, cycleWord: String, onUpdate: (StopCondition) -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            when (rule) {
                is StopCondition.Cycles -> Adjuster(
                    label = "${rule.count} $cycleWord",
                    onMinus = { onUpdate(StopCondition.Cycles((rule.count - stepFor(rule.count)).coerceAtLeast(1))) },
                    onPlus = { onUpdate(StopCondition.Cycles((rule.count + stepFor(rule.count)).coerceAtMost(StopConditions.MAX_CYCLES))) },
                )
                is StopCondition.Elapsed -> Adjuster(
                    label = "After ${StopConditions.describe(rule)}",
                    onMinus = { onUpdate(StopCondition.Elapsed((rule.minutes - minuteStep(rule.minutes)).coerceAtLeast(1))) },
                    onPlus = { onUpdate(StopCondition.Elapsed((rule.minutes + minuteStep(rule.minutes)).coerceAtMost(StopConditions.MAX_ELAPSED_MINUTES))) },
                )
                is StopCondition.AtClockTime -> Text("At ${StopConditions.describe(rule)}", style = MaterialTheme.typography.titleSmall)
                is StopCondition.BatteryBelow -> Adjuster(
                    label = "Battery below ${rule.percent}% (not charging)",
                    onMinus = { onUpdate(StopCondition.BatteryBelow((rule.percent - 5).coerceAtLeast(StopConditions.BATTERY_RANGE.first))) },
                    onPlus = { onUpdate(StopCondition.BatteryBelow((rule.percent + 5).coerceAtMost(StopConditions.BATTERY_RANGE.last))) },
                )
            }
        }
        IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, contentDescription = "Remove rule ${StopConditions.describe(rule)}") }
    }
}

@Composable
private fun Adjuster(label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).semantics { contentDescription = label })
        FilledTonalIconButton(onClick = onMinus) { Text("−") }
        Spacer(Modifier.width(Spacing.xs))
        FilledTonalIconButton(onClick = onPlus) { Text("+") }
    }
}

private fun stepFor(n: Int) = when {
    n >= 1_000 -> 100
    n >= 100 -> 10
    n >= 20 -> 5
    else -> 1
}

private fun minuteStep(m: Int) = when {
    m >= 120 -> 30
    m >= 30 -> 10
    else -> 5
}
