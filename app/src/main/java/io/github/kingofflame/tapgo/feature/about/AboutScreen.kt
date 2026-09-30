@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.kingofflame.tapgo.BuildConfig
import io.github.kingofflame.tapgo.ads.BannerAd
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.SettingRow
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.navigation.AppLinks
import io.github.kingofflame.tapgo.ui.theme.Spacing

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    fun open(uri: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
    Scaffold(topBar = { TapGoTopBar("About", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            TapGoCard {
                Text("TapGo - Auto Clicker", style = MaterialTheme.typography.titleLarge)
                Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "An offline-first auto clicker and gesture workflow builder. TapGo only performs the steps you " +
                        "configure — it never decides on its own what to press.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (BuildConfig.ADS_TEST_MODE) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text("Ads: Google test mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            SectionHeader("Contact")
            SettingRow("Email support", AppLinks.SUPPORT_EMAIL, Icons.Rounded.Email) { open("mailto:${AppLinks.SUPPORT_EMAIL}") }
            SettingRow("Website & FAQ", AppLinks.WEBSITE_URL, Icons.AutoMirrored.Rounded.OpenInNew) { open(AppLinks.WEBSITE_URL) }
            SectionHeader("Use responsibly")
            Text(
                "Automation must follow the terms of the apps and games you use. Don't use TapGo for spam, fake engagement, " +
                    "clicking ads, or anything that bypasses security. TapGo is not affiliated with any other app or game.",
                style = MaterialTheme.typography.bodyMedium,
            )
            SectionHeader("Open-source licences")
            Text(
                "Built with Kotlin, Jetpack Compose, AndroidX (Room, DataStore, Navigation, Lifecycle) and kotlinx libraries " +
                    "(Apache License 2.0), plus Google Play Billing, Google Mobile Ads and the User Messaging Platform " +
                    "(Android Software Development Kit License).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BannerAd(AdSurface.About)
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
