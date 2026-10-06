@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kingofflame.tapgo.ui.components.Bullet
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.theme.Spacing

/**
 * Prominent disclosure for the AccessibilityService. Wording must stay in sync with:
 * res/values/strings.xml (accessibility_service_description), docs/PRIVACY_POLICY.md,
 * docs/ACCESSIBILITY_DECLARATION_DRAFT.md and the Play Console declaration.
 */
object DisclosureCopy {
    const val TITLE = "Accessibility permission"
    const val INTRO = "TapGo needs Android's Accessibility Service permission to perform the taps, swipes and " +
        "holds that you set up. Please read how it is used before you continue."

    val why = listOf(
        "Perform only the tap, double-tap, swipe, hold and wait steps you create and start yourself.",
        "Show TapGo's floating Play / Pause / Stop controls and your target markers over other apps.",
        "Watch Me (optional): while you record, catch your own taps and swipes on TapGo's layer, perform them " +
            "for you, and save them as steps.",
    )
    val access = listOf(
        "The ability to perform touch gestures on your screen, at the positions you choose.",
        "Your screen size, so saved positions land in the right place.",
    )
    val never = listOf(
        "TapGo does not read or collect what is on your screen or what you type. Watch Me records only where " +
            "you touch, only while you record, and keeps it on your device.",
        "TapGo never decides by itself what to press — it only replays your configured steps.",
        "No data obtained through this permission is collected, stored off your device or shared.",
        "Automation never starts on its own: you press Play, or you set a schedule yourself (and can turn it off anytime).",
    )
    val control = listOf(
        "Stop any run instantly with the red Stop button, or by turning the service off.",
        "You can decline now and still browse and build workflows; automation stays off.",
        "You can review this notice anytime in Settings → Accessibility permission.",
    )
}

@Composable
fun DisclosureContent(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Accessibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            DisclosureCopy.TITLE,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(DisclosureCopy.INTRO, style = MaterialTheme.typography.bodyLarge)
        DisclosureSection(Icons.Rounded.CheckCircle, "Why TapGo needs it", DisclosureCopy.why)
        DisclosureSection(Icons.Rounded.ToggleOn, "What it can access", DisclosureCopy.access)
        DisclosureSection(Icons.Rounded.Block, "What TapGo never does", DisclosureCopy.never)
        DisclosureSection(Icons.Rounded.Lock, "You stay in control", DisclosureCopy.control)
    }
}

@Composable
private fun DisclosureSection(icon: ImageVector, title: String, lines: List<String>) {
    TapGoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Spacing.sm))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        Spacer(Modifier.height(Spacing.sm))
        lines.forEach { Bullet(it, Modifier.fillMaxWidth()) }
        Spacer(Modifier.padding(bottom = Spacing.xxs))
    }
}
