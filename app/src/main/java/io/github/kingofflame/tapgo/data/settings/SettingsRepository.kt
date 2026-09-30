package io.github.kingofflame.tapgo.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.kingofflame.tapgo.core.ads.InterstitialCounters
import io.github.kingofflame.tapgo.core.billing.CachedEntitlements
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.QuickSettings
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tapgo_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = false,
    val onboardingComplete: Boolean = false,
    /** Affirmative consent given on the in-app Accessibility disclosure screen. */
    val disclosureAccepted: Boolean = false,
    val disclosureAcceptedAtMs: Long = 0,
    val quick: QuickSettings = QuickSettings(),
    val maxRunMinutes: Int = DEFAULT_MAX_RUN_MINUTES,
    val stopOnScreenOff: Boolean = true,
) {
    companion object {
        const val DEFAULT_MAX_RUN_MINUTES = 60
        val MAX_RUN_OPTIONS = listOf(10, 30, 60, 120, 240, 480)
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val onboarding = booleanPreferencesKey("onboarding_complete")
        val disclosure = booleanPreferencesKey("disclosure_accepted")
        val disclosureAt = longPreferencesKey("disclosure_accepted_at")
        val quickInterval = longPreferencesKey("quick_interval_ms")
        val quickTap = longPreferencesKey("quick_tap_ms")
        val quickSwipe = longPreferencesKey("quick_swipe_ms")
        val quickRepeat = intPreferencesKey("quick_repeat_count") // 0 = until stopped
        val maxRun = intPreferencesKey("max_run_minutes")
        val stopOnScreenOff = booleanPreferencesKey("stop_on_screen_off")

        val entPro = booleanPreferencesKey("ent_pro")
        val entRemoveAds = booleanPreferencesKey("ent_remove_ads")
        val entVerifiedAt = longPreferencesKey("ent_verified_at")

        val adTotalRuns = intPreferencesKey("ad_total_runs")
        val adRunsSince = intPreferencesKey("ad_runs_since")
        val adLastShown = longPreferencesKey("ad_last_shown")
        val adDay = longPreferencesKey("ad_day")
        val adToday = intPreferencesKey("ad_today")
    }

    private val data = context.dataStore.data

    val settings: Flow<AppSettings> = data.map { p ->
        val repeatCount = p[Keys.quickRepeat] ?: 0
        AppSettings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            dynamicColor = p[Keys.dynamic] ?: false,
            onboardingComplete = p[Keys.onboarding] ?: false,
            disclosureAccepted = p[Keys.disclosure] ?: false,
            disclosureAcceptedAtMs = p[Keys.disclosureAt] ?: 0,
            quick = QuickSettings(
                intervalMs = p[Keys.quickInterval] ?: Limits.DEFAULT_QUICK_INTERVAL_MS,
                tapDurationMs = p[Keys.quickTap] ?: Limits.DEFAULT_TAP_DURATION_MS,
                swipeDurationMs = p[Keys.quickSwipe] ?: Limits.DEFAULT_SWIPE_DURATION_MS,
                repeat = if (repeatCount <= 0) Repeat.UntilStopped else Repeat.Times(repeatCount),
            ).sanitized(),
            maxRunMinutes = p[Keys.maxRun] ?: AppSettings.DEFAULT_MAX_RUN_MINUTES,
            stopOnScreenOff = p[Keys.stopOnScreenOff] ?: true,
        )
    }

    val cachedEntitlements: Flow<CachedEntitlements?> = data.map { p ->
        val at = p[Keys.entVerifiedAt] ?: return@map null
        CachedEntitlements(Entitlements(pro = p[Keys.entPro] ?: false, removeAds = p[Keys.entRemoveAds] ?: false), at)
    }

    val interstitialCounters: Flow<InterstitialCounters> = data.map { p ->
        InterstitialCounters(
            totalCompletedRuns = p[Keys.adTotalRuns] ?: 0,
            runsSinceLastInterstitial = p[Keys.adRunsSince] ?: 0,
            lastShownAtMs = p[Keys.adLastShown] ?: 0,
            shownOnDay = p[Keys.adDay] ?: -1,
            shownTodayCount = p[Keys.adToday] ?: 0,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[Keys.dynamic] = enabled }
    suspend fun setOnboardingComplete() = context.dataStore.edit { it[Keys.onboarding] = true }

    suspend fun setDisclosureAccepted(accepted: Boolean, nowMs: Long = System.currentTimeMillis()) =
        context.dataStore.edit {
            it[Keys.disclosure] = accepted
            it[Keys.disclosureAt] = if (accepted) nowMs else 0
        }

    suspend fun setQuickSettings(quick: QuickSettings) = context.dataStore.edit {
        val q = quick.sanitized()
        it[Keys.quickInterval] = q.intervalMs
        it[Keys.quickTap] = q.tapDurationMs
        it[Keys.quickSwipe] = q.swipeDurationMs
        it[Keys.quickRepeat] = (q.repeat as? Repeat.Times)?.count ?: 0
    }

    suspend fun setMaxRunMinutes(minutes: Int) = context.dataStore.edit { it[Keys.maxRun] = minutes.coerceIn(1, 24 * 60) }
    suspend fun setStopOnScreenOff(enabled: Boolean) = context.dataStore.edit { it[Keys.stopOnScreenOff] = enabled }

    suspend fun saveEntitlements(cache: CachedEntitlements) = context.dataStore.edit {
        it[Keys.entPro] = cache.entitlements.pro
        it[Keys.entRemoveAds] = cache.entitlements.removeAds
        it[Keys.entVerifiedAt] = cache.verifiedAtMs
    }

    suspend fun updateInterstitialCounters(transform: (InterstitialCounters) -> InterstitialCounters) {
        val updated = transform(interstitialCounters.first())
        context.dataStore.edit {
            it[Keys.adTotalRuns] = updated.totalCompletedRuns
            it[Keys.adRunsSince] = updated.runsSinceLastInterstitial
            it[Keys.adLastShown] = updated.lastShownAtMs
            it[Keys.adDay] = updated.shownOnDay
            it[Keys.adToday] = updated.shownTodayCount
        }
    }
}
