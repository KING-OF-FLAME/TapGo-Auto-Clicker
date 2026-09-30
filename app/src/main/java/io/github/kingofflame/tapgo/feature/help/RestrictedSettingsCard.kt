@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.help

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.kingofflame.tapgo.automation.AccessibilityStatus
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.theme.Spacing

/**
 * Shown only for APK installs on Android 13+, where Android blocks turning on accessibility services
 * with an "App was denied access" / "Restricted setting" dialog. Play Store installs never see this.
 */
@Composable
fun RestrictedSettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val show = remember { AccessibilityStatus.needsRestrictedSettingsHint(context) }
    if (!show) return
    TapGoCard(modifier = modifier, container = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(Spacing.sm))
            Text(
                "Seeing “App was denied access”?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "Android shows this for apps installed from an APK file instead of the Play Store. It is a standard " +
                "Android safety step, not a problem with TapGo. To allow it:\n" +
                "1. Tap “Open App info” below.\n" +
                "2. Tap ⋮ (top-right) → “Allow restricted settings” and confirm.\n" +
                "3. Come back and turn on “TapGo gestures” in Accessibility settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Spacer(Modifier.height(Spacing.md))
        FilledTonalButton(
            onClick = { AccessibilityStatus.openAppInfo(context) },
            modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget),
        ) { Text("Open App info") }
    }
}
