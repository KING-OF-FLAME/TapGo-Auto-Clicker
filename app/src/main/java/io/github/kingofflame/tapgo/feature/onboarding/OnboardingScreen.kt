@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.automation.AccessibilityStatus
import io.github.kingofflame.tapgo.ui.theme.BrandColors
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.launch

private const val PAGE_WELCOME = 0
private const val PAGE_HOW = 1
private const val PAGE_DISCLOSURE = 2
private const val PAGE_ENABLE = 3

/**
 * First-run flow. The prominent disclosure (page 3) is always shown before Android's
 * Accessibility settings can be opened, and it can be declined.
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableIntStateOf(PAGE_WELCOME) }

    fun finish() {
        scope.launch {
            container?.settingsRepository?.setOnboardingComplete()
            onFinished()
        }
    }

    Surface(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = page,
            transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() },
            label = "onboarding",
        ) { current ->
            when (current) {
                PAGE_WELCOME -> WelcomePage(onNext = { page = PAGE_HOW })
                PAGE_HOW -> HowItWorksPage(onNext = { page = PAGE_DISCLOSURE }, onBack = { page = PAGE_WELCOME })
                PAGE_DISCLOSURE -> Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .safeDrawingPadding()
                            .padding(horizontal = Spacing.gutter, vertical = Spacing.lg),
                    ) { DisclosureContent() }
                    DisclosureButtons(
                        accepted = false,
                        onDecline = {
                            scope.launch { container?.settingsRepository?.setDisclosureAccepted(false) }
                            finish()
                        },
                        onAccept = {
                            scope.launch { container?.settingsRepository?.setDisclosureAccepted(true) }
                            page = PAGE_ENABLE
                        },
                    )
                }
                else -> EnablePage(
                    onOpenSettings = { AccessibilityStatus.openSettings(context) },
                    onDone = ::finish,
                )
            }
        }
    }
}

@Composable
private fun PageScaffold(
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) { content() }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (secondary != null && onSecondary != null) {
                TextButton(onClick = onSecondary, modifier = Modifier.heightIn(min = Spacing.touchTarget)) { Text(secondary) }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = onPrimary, modifier = Modifier.heightIn(min = Spacing.touchTarget)) { Text(primary) }
        }
    }
}

@Composable
private fun WelcomePage(onNext: () -> Unit) {
    PageScaffold(primary = "Get started", onPrimary = onNext) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Brush.linearGradient(listOf(BrandColors.Ink, BrandColors.Ink2))),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(120.dp).clip(CircleShape).background(BrandColors.Flame.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(Brush.linearGradient(listOf(BrandColors.Flame, BrandColors.Ember))),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = Color.White) }
            }
        }
        Text("TapGo", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        Text(
            "Automate repetitive taps and swipes — exactly the way you set them up.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Feature(Icons.Rounded.TouchApp, "Auto tap in seconds", "Drop a target, press play.")
        Feature(Icons.Rounded.ViewTimeline, "Visual workflows", "Chain taps, swipes, holds and waits.")
        Feature(Icons.Rounded.Lock, "Private by design", "Workflows stay on this device. No account.")
    }
}

@Composable
private fun HowItWorksPage(onNext: () -> Unit, onBack: () -> Unit) {
    PageScaffold(primary = "Continue", onPrimary = onNext, secondary = "Back", onSecondary = onBack) {
        Text("How it works", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Feature(Icons.Rounded.TouchApp, "1 · Place targets", "Drag numbered markers where you want taps, or draw a swipe.")
        Feature(Icons.Rounded.Swipe, "2 · Press Play", "TapGo repeats your steps with the timing you choose.")
        Feature(Icons.Rounded.PanTool, "3 · You're in control", "Pause or stop instantly from the floating controls.")
        Feature(Icons.Rounded.Stop, "Nothing runs on its own", "Automation only starts when you press Play.")
        Text(
            "Please use automation responsibly and follow the rules of the apps and games you use.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EnablePage(onOpenSettings: () -> Unit, onDone: () -> Unit) {
    PageScaffold(primary = "Open Accessibility settings", onPrimary = onOpenSettings, secondary = "Finish", onSecondary = onDone) {
        Text("Turn on TapGo gestures", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text(
            "Android will show its own permission screen. Steps:",
            style = MaterialTheme.typography.bodyLarge,
        )
        EnableSteps()
        io.github.kingofflame.tapgo.feature.help.RestrictedSettingsCard()
        Text(
            "Come back to TapGo when you're done and tap Finish. You can also do this later from Help & permissions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun EnableSteps() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        listOf(
            "Open Accessibility settings.",
            "Find “Installed apps” or “Downloaded apps”, then “TapGo gestures”.",
            "Switch it on and confirm Android's dialog.",
            "Return to TapGo.",
        ).forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                Spacer(Modifier.width(Spacing.md))
                Text(s, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = Spacing.xxs))
            }
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.width(Spacing.lg))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(name = "Onboarding welcome", heightDp = 800)
@Composable
private fun WelcomePreview() {
    TapGoTheme { Surface { WelcomePage(onNext = {}) } }
}
