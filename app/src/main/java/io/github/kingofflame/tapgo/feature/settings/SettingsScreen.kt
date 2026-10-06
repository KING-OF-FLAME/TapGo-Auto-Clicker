@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.ads.BannerAd
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.data.settings.AppSettings
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.SettingRow
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.findActivity
import io.github.kingofflame.tapgo.ui.navigation.Routes
import io.github.kingofflame.tapgo.ui.theme.Spacing
import io.github.kingofflame.tapgo.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by (container?.settingsRepository?.settings ?: flowOf(AppSettings())).collectAsStateWithLifecycle(AppSettings())
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val privacyOptions by (container?.ads?.privacyOptionsRequired ?: MutableStateFlow(false)).collectAsStateWithLifecycle()
    val repo = container?.settingsRepository

    Scaffold(topBar = { TapGoTopBar("Settings") }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.gutter),
        ) {
            SectionHeader("Appearance")
            TapGoCard {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { repo?.setThemeMode(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(mode.name) }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(Spacing.sm))
                    SettingRow(
                        title = "Match wallpaper colours",
                        subtitle = "Use Android dynamic colour instead of TapGo's palette",
                        icon = Icons.Rounded.Palette,
                        checked = settings.dynamicColor,
                        onClick = { scope.launch { repo?.setDynamicColor(!settings.dynamicColor) } },
                    )
                }
            }

            SectionHeader("Automation safety")
            TapGoCard {
                Text("Maximum run time", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Every run stops automatically after this long, even if set to repeat until stopped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    AppSettings.MAX_RUN_OPTIONS.forEach { minutes ->
                        val allowed = minutes <= FeatureGate.maxRunMinutes(entitlements)
                        FilterChip(
                            selected = settings.maxRunMinutes == minutes,
                            onClick = {
                                if (allowed) scope.launch { repo?.setMaxRunMinutes(minutes) } else nav.navigate(Routes.PRO)
                            },
                            label = {
                                Text((if (minutes < 60) "$minutes min" else "${minutes / 60} h") + if (allowed) "" else " · Max")
                            },
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                SettingRow(
                    title = "Stop when screen turns off",
                    subtitle = "Recommended. Prevents taps while your phone is locked.",
                    icon = Icons.Rounded.ScreenLockPortrait,
                    checked = settings.stopOnScreenOff,
                    onClick = { scope.launch { repo?.setStopOnScreenOff(!settings.stopOnScreenOff) } },
                )
            }

            SectionHeader("Permissions & privacy")
            SettingRow(
                title = "Accessibility permission",
                subtitle = if (settings.disclosureAccepted) "Consent given · review or withdraw" else "Not accepted · review notice",
                icon = Icons.Rounded.Accessibility,
                onClick = { nav.navigate(Routes.DISCLOSURE) },
            )
            SettingRow(
                title = "Help & permissions",
                subtitle = "Service status, setup steps, troubleshooting",
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                onClick = { nav.navigate(Routes.HELP) },
            )
            SettingRow(
                title = "Privacy",
                subtitle = "What stays on your device and what the ad and billing SDKs process",
                icon = Icons.Rounded.PrivacyTip,
                onClick = { nav.navigate(Routes.PRIVACY) },
            )
            if (privacyOptions && !entitlements.adFree) {
                SettingRow(
                    title = "Ad privacy choices",
                    subtitle = "Change your consent for personalised ads",
                    icon = Icons.Rounded.Shield,
                    onClick = { context.findActivity()?.let { container?.ads?.showPrivacyOptions(it) } },
                )
            }

            SectionHeader("TapGo")
            SettingRow(
                title = if (entitlements.plus) "TapGo ${entitlements.tier.name} · active" else "TapGo plans",
                subtitle = if (entitlements.max) "Thank you for your support" else "Plus, Pro and Max: monthly, yearly or lifetime",
                icon = Icons.Rounded.WorkspacePremium,
                onClick = { nav.navigate(Routes.PRO) },
            )
            SettingRow(
                title = "About",
                subtitle = "Version, licences, contact",
                icon = Icons.Rounded.Info,
                onClick = { nav.navigate(Routes.ABOUT) },
            )
            BannerAd(AdSurface.Settings)
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
