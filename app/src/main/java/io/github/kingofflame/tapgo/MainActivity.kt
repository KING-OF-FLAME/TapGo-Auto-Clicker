package io.github.kingofflame.tapgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kingofflame.tapgo.data.settings.AppSettings
import io.github.kingofflame.tapgo.ui.TapGoAppRoot
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {

    private val container: AppContainer get() = (application as TapGoApplication).container

    /** Null until DataStore has been read once; the splash screen stays up only until then. */
    private val initialSettings = MutableStateFlow<AppSettings?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        splash.setKeepOnScreenCondition { initialSettings.value == null }
        lifecycleScope.launch { initialSettings.value = container.settingsRepository.settings.first() }

        setContent {
            val loaded by initialSettings.collectAsStateWithLifecycle()
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(loaded ?: AppSettings())
            val start = loaded ?: return@setContent
            CompositionLocalProvider(LocalAppContainer provides container) {
                TapGoTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                    TapGoAppRoot(startOnboarding = !start.onboardingComplete)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        container.billing.refresh()
        lifecycleScope.launch {
            val settings = container.settingsRepository.settings.first()
            if (settings.onboardingComplete) {
                container.ads.gatherConsent(this@MainActivity)
                container.ads.maybeShowInterstitial(this@MainActivity)
            }
        }
    }
}
