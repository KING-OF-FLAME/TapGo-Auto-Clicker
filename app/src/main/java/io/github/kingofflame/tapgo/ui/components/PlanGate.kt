package io.github.kingofflame.tapgo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.ui.theme.BrandColors
import io.github.kingofflame.tapgo.ui.theme.Radii
import io.github.kingofflame.tapgo.ui.theme.Spacing

/** Brand gradient for each paid plan, used by badges, the paywall and locked-feature cards. */
fun planGradient(tier: Tier): List<Color> = when (tier) {
    Tier.Free -> listOf(Color(0xFF8E8A99), Color(0xFF6F6B7A))
    Tier.Plus -> listOf(BrandColors.Lagoon, Color(0xFF1E9C90))
    Tier.Pro -> listOf(BrandColors.Violet, Color(0xFF4B2FD1))
    Tier.Max -> listOf(BrandColors.Flame, BrandColors.Ember)
}

/** Small "PRO"-style label showing which plan unlocks something. */
@Composable
fun PlanBadge(tier: Tier, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(Brush.horizontalGradient(planGradient(tier)))
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
            .semantics { contentDescription = "Included in TapGo ${tier.name}" },
    ) {
        Text(tier.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

/**
 * Inline teaser for a feature the user's plan doesn't include: what it does, which plan has it and
 * one clear way to get it. Never looks broken or disabled.
 */
@Composable
fun LockedFeatureCard(capability: Capability, onUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(Radii.md),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(planGradient(capability.tier))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(capability.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(Spacing.xs))
                    PlanBadge(capability.tier)
                }
                Text(capability.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(Spacing.sm))
            Button(onClick = onUpgrade, modifier = Modifier.heightIn(min = Spacing.touchTarget)) { Text("Unlock") }
        }
    }
}

/** Full-screen version for screens that belong to a paid feature (History, Schedules, Chains…). */
@Composable
fun LockedFeatureScreen(
    capability: Capability,
    icon: ImageVector,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
    points: List<String> = emptyList(),
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(Brush.linearGradient(planGradient(capability.tier))),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp)) }
        PlanBadge(capability.tier)
        Text(capability.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            capability.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        points.forEach {
            Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.heightIn(min = Spacing.sm))
        Button(onClick = onUpgrade, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) {
            Text("Get TapGo ${capability.tier.name}")
        }
        Text(
            "Monthly, yearly or once for life. Prices are shown by Google Play.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Explains what [capability] needs and offers the plans screen. */
@Composable
fun UpgradeDialog(capability: Capability, onDismiss: () -> Unit, onSeePlans: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { PlanBadge(capability.tier) },
        title = { Text(capability.title, textAlign = TextAlign.Center) },
        text = {
            Text(
                "${capability.description}\n\nIncluded in TapGo ${capability.tier.name}" +
                    (if (capability.tier != Tier.Max) " and above." else "."),
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onSeePlans) { Text("See plans") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
