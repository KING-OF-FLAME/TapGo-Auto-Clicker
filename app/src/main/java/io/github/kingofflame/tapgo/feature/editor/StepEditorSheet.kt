@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.kingofflame.tapgo.automation.AccessibilityGestureDispatcher
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.ScrollDirection
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import io.github.kingofflame.tapgo.ui.ActionText
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun StepEditorSheet(
    index: Int,
    step: Step,
    onDismiss: () -> Unit,
    onChange: (Action) -> Unit,
    onPlaceOnScreen: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter)
                .navigationBarsPadding()
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text("Step ${index + 1} · ${ActionText.title(step.action)}", style = MaterialTheme.typography.titleLarge)
            when (val a = step.action) {
                is Action.Tap -> {
                    PointEditor("Position", a.point) { onChange(a.copy(point = it)) }
                    PlaceButton(onPlaceOnScreen)
                    LabeledSlider("Tap length", a.durationMs, Limits.MIN_TAP_DURATION_MS..Limits.MAX_TAP_DURATION_MS) {
                        onChange(a.copy(durationMs = it))
                    }
                }
                is Action.DoubleTap -> {
                    PointEditor("Position", a.point) { onChange(a.copy(point = it)) }
                    PlaceButton(onPlaceOnScreen)
                    LabeledSlider("Tap length", a.durationMs, Limits.MIN_TAP_DURATION_MS..300L) { onChange(a.copy(durationMs = it)) }
                    LabeledSlider("Gap between taps", a.gapMs, Limits.MIN_DOUBLE_TAP_GAP_MS..Limits.MAX_DOUBLE_TAP_GAP_MS) {
                        onChange(a.copy(gapMs = it))
                    }
                }
                is Action.MultiTap -> {
                    val deviceMax = remember { AccessibilityGestureDispatcher.maxFingers() }
                    val maxFingers = minOf(Limits.MAX_MULTI_TAP_POINTS, deviceMax).coerceAtLeast(Limits.MIN_MULTI_TAP_POINTS)
                    if (deviceMax < Limits.MIN_MULTI_TAP_POINTS) {
                        Text(
                            "This phone doesn't support multi-finger gestures through Android's accessibility API.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Stepper("Fingers", a.points.size, Limits.MIN_MULTI_TAP_POINTS..maxFingers) { count ->
                        onChange(a.copy(points = WorkflowEditing.resizePoints(a.points, count)))
                    }
                    Text(
                        "All fingers touch the screen at the same moment. Use “Place on screen” to drag each one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PlaceButton(onPlaceOnScreen)
                    LabeledSlider("Hold all fingers for", a.durationMs, Limits.MIN_TAP_DURATION_MS..Limits.MAX_TAP_DURATION_MS) {
                        onChange(a.copy(durationMs = it))
                    }
                }
                is Action.LongPress -> {
                    PointEditor("Position", a.point) { onChange(a.copy(point = it)) }
                    PlaceButton(onPlaceOnScreen)
                    LabeledSlider("Hold for", a.durationMs, Limits.MIN_LONG_PRESS_MS..Limits.MAX_LONG_PRESS_MS) {
                        onChange(a.copy(durationMs = it))
                    }
                }
                is Action.Swipe -> {
                    PointEditor("Start", a.start) { onChange(a.copy(start = it)) }
                    PointEditor("End", a.end) { onChange(a.copy(end = it)) }
                    PlaceButton(onPlaceOnScreen)
                    LabeledSlider("Swipe speed (duration)", a.durationMs, Limits.MIN_SWIPE_DURATION_MS..Limits.MAX_SWIPE_DURATION_MS) {
                        onChange(a.copy(durationMs = it))
                    }
                }
                is Action.Scroll -> {
                    Text("Direction", style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val options = ScrollDirection.entries
                        options.forEachIndexed { i, d ->
                            SegmentedButton(
                                selected = a.direction == d,
                                onClick = { onChange(a.copy(direction = d)) },
                                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            ) { Text(d.name) }
                        }
                    }
                    Text(
                        "“Down” shows content further down the page, like swiping your finger up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column {
                        Text(
                            "Distance · ${(a.distance * 100).roundToInt()}% of the screen",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Slider(
                            value = a.distance,
                            onValueChange = { onChange(a.copy(distance = (it * 20).roundToInt() / 20f)) },
                            valueRange = Limits.MIN_SCROLL_DISTANCE..Limits.MAX_SCROLL_DISTANCE,
                            modifier = Modifier.semantics { contentDescription = "Scroll distance" },
                        )
                    }
                    PointEditor("Scroll area centre", a.anchor) { onChange(a.copy(anchor = it)) }
                    PlaceButton(onPlaceOnScreen)
                    LabeledSlider("Scroll speed (duration)", a.durationMs, Limits.MIN_SWIPE_DURATION_MS..Limits.MAX_SWIPE_DURATION_MS) {
                        onChange(a.copy(durationMs = it))
                    }
                }
                is Action.Wait -> {
                    LabeledSlider("Wait for", a.durationMs, 0L..600_000L) { onChange(a.copy(durationMs = it)) }
                    Text(
                        "Gestures are always at least ${Limits.MIN_GAP_BETWEEN_GESTURES_MS} ms apart, even with a 0 ms wait.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is Action.Loop -> {
                    Text(
                        "Repeats the steps directly above this one. A section can't contain another loop.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Stepper("Steps in section", a.span, Limits.MIN_LOOP_SPAN..minOf(Limits.MAX_LOOP_SPAN, index.coerceAtLeast(1))) {
                        onChange(a.copy(span = it))
                    }
                    Stepper("Run section", a.times, Limits.MIN_LOOP_TIMES..Limits.MAX_LOOP_TIMES, suffix = " times") {
                        onChange(a.copy(times = it))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceButton(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) {
        Icon(Icons.Rounded.AdsClick, contentDescription = null)
        Spacer(Modifier.width(Spacing.sm))
        Text("Place on screen")
    }
}

@Composable
private fun PointEditor(label: String, point: NormalizedPoint, onChange: (NormalizedPoint) -> Unit) {
    Column {
        Text("$label · ${ActionText.point(point)}", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("X", Modifier.width(Spacing.xl), style = MaterialTheme.typography.labelLarge)
            Slider(
                value = point.x,
                onValueChange = { onChange(point.copy(x = it)) },
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label horizontal position" },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Y", Modifier.width(Spacing.xl), style = MaterialTheme.typography.labelLarge)
            Slider(
                value = point.y,
                onValueChange = { onChange(point.copy(y = it)) },
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label vertical position" },
            )
        }
    }
}

/** Log-scale millisecond slider so both 50 ms and 5 min are easy to reach. */
@Composable
fun LabeledSlider(label: String, valueMs: Long, rangeMs: LongRange, onChange: (Long) -> Unit) {
    val lo = rangeMs.first.toDouble()
    val hi = rangeMs.last.toDouble()
    val offset = if (lo <= 0.0) 1.0 else 0.0 // allow 0 on a log scale
    val a = lo + offset
    val b = hi + offset
    val position = (ln((valueMs.coerceIn(rangeMs) + offset) / a) / ln(b / a)).toFloat().coerceIn(0f, 1f)
    Column {
        Text("$label · ${ActionText.ms(valueMs)}", style = MaterialTheme.typography.titleSmall)
        Slider(
            value = position,
            onValueChange = { p ->
                val raw = a * (b / a).pow(p.toDouble()) - offset
                val snapped = when {
                    raw < 100 -> raw.roundToLong()
                    raw < 1_000 -> (raw / 10).roundToLong() * 10
                    raw < 10_000 -> (raw / 100).roundToLong() * 100
                    else -> (raw / 1_000).roundToLong() * 1_000
                }
                onChange(snapped.coerceIn(rangeMs))
            },
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = ActionText.ms(valueMs)
            },
        )
    }
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, suffix: String = "", onChange: (Int) -> Unit) {
    val step = when {
        value >= 1_000 -> 100
        value >= 100 -> 10
        else -> 1
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        FilledTonalIconButton(
            onClick = { onChange((value - step).coerceIn(range)) },
            enabled = value > range.first,
        ) { Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label") }
        Text(
            "$value$suffix",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = Spacing.md).semantics { contentDescription = "$label $value$suffix" },
        )
        FilledTonalIconButton(
            onClick = { onChange((value + step).coerceIn(range)) },
            enabled = value < range.last,
        ) { Icon(Icons.Rounded.Add, contentDescription = "Increase $label") }
    }
    Spacer(Modifier.height(Spacing.xxs))
}

