@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.ads

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import io.github.kingofflame.tapgo.AppContainer
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.data.settings.AppSettings

/**
 * An anchored adaptive banner, rendered only when [io.github.kingofflame.tapgo.core.ads.AdPolicy]
 * allows it for [surface]. Clearly labelled so it cannot be mistaken for app content.
 */
@Composable
fun BannerAd(surface: AdSurface, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current ?: return
    val ads = container.ads
    if (!rememberAdAllowed(container, surface)) return
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Advertisement",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val widthDp = maxWidth.value.toInt()
            val unitId = ads.bannerUnitId
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = @Suppress("DEPRECATION") { context ->
                    AdView(context).apply {
                        setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
                        adUnitId = unitId
                        loadAd(AdRequest.Builder().build())
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}

/** Shared, reactive ad gate for in-app placements (banner and native). */
@Composable
internal fun rememberAdAllowed(container: AppContainer, surface: AdSurface): Boolean {
    val ads = container.ads
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(AppSettings())
    val entitlements by container.billing.entitlements.collectAsStateWithLifecycle()
    val canRequest by ads.canRequestAds.collectAsStateWithLifecycle()
    val sdkReady by ads.sdkReady.collectAsStateWithLifecycle()
    val runState by container.automationBridge.runState.collectAsStateWithLifecycle()
    val overlay by container.automationBridge.overlayVisible.collectAsStateWithLifecycle()
    // Reading the states above keeps this decision reactive.
    return !entitlements.adFree && canRequest && sdkReady && !runState.isActive && !overlay &&
        ads.bannerAllowed(surface, settings.onboardingComplete)
}
