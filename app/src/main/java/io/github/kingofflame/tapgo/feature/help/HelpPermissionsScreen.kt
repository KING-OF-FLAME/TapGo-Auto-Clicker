@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.automation.AccessibilityStatus
import io.github.kingofflame.tapgo.data.settings.AppSettings
import io.github.kingofflame.tapgo.feature.onboarding.EnableSteps
import io.github.kingofflame.tapgo.ui.components.Bullet
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.SettingRow
import io.github.kingofflame.tapgo.ui.components.StatusPill
import io.github.kingofflame.tapgo.ui.components.StatusTone
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlinx.coroutines.flow.flowOf

@Composable
fun HelpPermissionsScreen(onBack: () -> Unit, onOpenDisclosure: () -> Unit) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val settings by (container?.settingsRepository?.settings ?: flowOf(AppSettings()))
        .collectAsStateWithLifecycle(AppSettings())
    val connected by (container?.automationBridge?.serviceConnected ?: kotlinx.coroutines.flow.MutableStateFlow(false))
        .collectAsStateWithLifecycle()
    var enabled by remember { mutableStateOf(AccessibilityStatus.isEnabled(context)) }
    LifecycleResumeEffect(Unit) {
        enabled = AccessibilityStatus.isEnabled(context)
        onPauseOrDispose { }
    }
    val ready = settings.disclosureAccepted && enabled && connected

    Scaffold(topBar = { TapGoTopBar("Help & permissions", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            TapGoCard {
                StatusPill(
                    text = when {
                        ready -> "Automation ready"
                        !settings.disclosureAccepted -> "Consent needed"
                        !enabled -> "Service off"
                        else -> "Service starting…"
                    },
                    tone = if (ready) StatusTone.Positive else StatusTone.Warning,
                )
                Spacer(Modifier.height(Spacing.md))
                Text(
                    when {
                        ready -> "TapGo gestures is on. Start Quick Auto Click or run a workflow."
                        !settings.disclosureAccepted -> "Review and accept the Accessibility notice before turning the service on."
                        !enabled -> "Turn on “TapGo gestures” in Android Accessibility settings."
                        else -> "Android is connecting the service. If this persists, turn it off and on again."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(Spacing.md))
                if (!settings.disclosureAccepted) {
                    Button(onClick = onOpenDisclosure, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) {
                        Text("Review Accessibility notice")
                    }
                } else {
                    Button(
                        onClick = { AccessibilityStatus.openSettings(context) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget),
                    ) { Text(if (enabled) "Manage in Accessibility settings" else "Open Accessibility settings") }
                }
            }

            if (settings.disclosureAccepted && !enabled) {
                RestrictedSettingsCard()
                SectionHeader("How to turn it on")
                EnableSteps()
            }

            SectionHeader("Permissions TapGo uses")
            SettingRow(
                title = "Accessibility service (gestures)",
                subtitle = "Performs your configured taps and swipes and shows the floating controls. Required for automation.",
                icon = Icons.Rounded.Accessibility,
                onClick = onOpenDisclosure,
            )
            Text(
                "TapGo does not ask for “Display over other apps”: the floating controls belong to the accessibility " +
                    "service. It does not read screen content, contacts, files, location, camera or microphone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Tips")
            Bullet("Keep the floating controls away from your targets — taps land on whatever is on top.")
            Bullet("The red Stop button always ends a run immediately. Turning the screen off stops it too (Settings).")
            Bullet("Positions are saved relative to the screen. Run workflows in the orientation you created them in.")
            Bullet("Runs stop automatically after the maximum run time set in Settings.")

            SectionHeader("Troubleshooting")
            Bullet("Service keeps turning off: some phones stop background services to save battery. Allow TapGo to run unrestricted in battery settings.")
            Bullet("“App was denied access” / “Restricted setting” (Android 13+): shown for apps installed from an APK file. Open App info → ⋮ → Allow restricted settings, then turn the service on again. Play Store installs don't need this.")
            Bullet("Taps not landing: make sure a target isn't under the controls, and that the other app isn't blocking injected gestures.")

            SectionHeader("Turning it off")
            Text(
                "Open Accessibility settings → TapGo gestures → Off. You can also withdraw consent from the notice screen.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onOpenDisclosure, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget)) {
                Text("View Accessibility notice")
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
