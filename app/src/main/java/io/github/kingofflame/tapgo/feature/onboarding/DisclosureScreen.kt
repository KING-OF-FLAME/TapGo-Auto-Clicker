@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.data.settings.AppSettings
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Stand-alone, re-openable disclosure (Settings → Accessibility permission). */
@Composable
fun DisclosureScreen(onBack: () -> Unit, onAccepted: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val settings by (container?.settingsRepository?.settings ?: flowOf(AppSettings()))
        .collectAsStateWithLifecycle(AppSettings())
    Scaffold(
        topBar = { TapGoTopBar("Accessibility permission", onBack = onBack) },
        bottomBar = {
            DisclosureButtons(
                accepted = settings.disclosureAccepted,
                onDecline = {
                    scope.launch {
                        container?.settingsRepository?.setDisclosureAccepted(false)
                        container?.automationBridge?.stopEverything()
                        onBack()
                    }
                },
                onAccept = {
                    scope.launch {
                        container?.settingsRepository?.setDisclosureAccepted(true)
                        onAccepted()
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter, vertical = Spacing.lg),
        ) {
            DisclosureContent()
            if (settings.disclosureAccepted) {
                Text(
                    "You agreed to this notice. Choosing “Decline” withdraws consent; TapGo then won't start " +
                        "automation, and you can also switch the service off in Android Accessibility settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
            }
        }
    }
}

@Composable
fun DisclosureButtons(accepted: Boolean, onDecline: () -> Unit, onAccept: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.gutter, vertical = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f).heightIn(min = Spacing.touchTarget)) {
                Text("Decline")
            }
            Button(onClick = onAccept, modifier = Modifier.weight(1.4f).heightIn(min = Spacing.touchTarget)) {
                Text(if (accepted) "Keep my consent" else "I agree, continue")
            }
        }
    }
}

@Preview(name = "Disclosure", heightDp = 1400)
@Composable
private fun DisclosurePreview() {
    TapGoTheme { Surface { DisclosureContent(Modifier.padding(Spacing.gutter)) } }
}
