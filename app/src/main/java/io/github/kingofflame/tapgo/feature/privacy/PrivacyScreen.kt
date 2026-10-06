@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.privacy

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.kingofflame.tapgo.ui.components.Bullet
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.navigation.AppLinks
import io.github.kingofflame.tapgo.ui.theme.Spacing

/** In-app privacy summary. Must stay consistent with docs/PRIVACY_POLICY.md and the Data safety form. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(topBar = { TapGoTopBar("Privacy", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            TapGoCard {
                Text("The short version", style = MaterialTheme.typography.titleMedium)
                Bullet("No account, no sign-in, no TapGo servers.")
                Bullet("Your workflows and settings are stored only on this device and are excluded from cloud backup.")
                Bullet("The Accessibility service performs only your configured gestures. It does not read or collect screen content.")
                Bullet("Free users see ads from Google AdMob, which processes data as described below.")
            }

            SectionHeader("Stored on your device")
            Bullet("Workflows: names, step types, positions (as screen percentages), timings, repeat settings.")
            Bullet("Preferences: theme, safety limits, whether you accepted the Accessibility notice.")
            Bullet("Chains, schedules and “run until” rules you create.")
            Bullet("Run history: start and end time, duration, cycles, gestures, why a run stopped and which step failed.")
            Bullet("Watch Me recordings: only the positions and timing of touches you make while recording.")
            Bullet("Purchase status cache so your plan works offline; ad frequency counters.")
            Text(
                "Uninstalling TapGo or clearing its storage deletes all of this. Exported files are saved only where you choose.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Accessibility service")
            Bullet("Used only to perform the taps, swipes, holds and waits you set up and start (with Play, or a schedule you set), and to show floating controls.")
            Bullet("Does not read window content, record the screen, capture keystrokes or observe other apps.")
            Bullet("Nothing obtained through this permission is collected, transmitted or shared.")

            SectionHeader("Third-party services")
            Bullet(
                "Google Mobile Ads (AdMob) + User Messaging Platform — shown only to users without an ad-free purchase. " +
                    "They may collect device identifiers (such as the advertising ID), IP address, approximate location " +
                    "derived from IP, app interactions with ads and diagnostics, for advertising, analytics and fraud " +
                    "prevention. Consent is requested where required by law.",
            )
            Bullet(
                "Google Play Billing — processes purchases. TapGo receives purchase status and a purchase token; " +
                    "payment details are handled by Google, never by TapGo.",
            )
            Text(
                "TapGo itself does not include analytics or crash-reporting SDKs and does not sell personal data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Your choices")
            Bullet("Ad privacy choices are available in Settings when required in your region.")
            Bullet("Any plan, Remove Ads or an active 7-day ad pass stops ad requests entirely.")
            Bullet("You can withdraw Accessibility consent and turn the service off at any time.")

            Spacer(Modifier.height(Spacing.md))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.PRIVACY_POLICY_URL)))
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget),
            ) { Text("Read the full privacy policy") }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
