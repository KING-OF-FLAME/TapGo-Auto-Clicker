package io.github.kingofflame.tapgo.core.ads

/** Every place an ad could conceivably appear. Only a few are ever allowed. */
enum class AdSurface {
    Home,
    Workflows,
    Settings,
    About,
    Editor,
    QuickSetup,
    Paywall,
    Onboarding,
    Disclosure,
    HelpPermissions,
    Privacy,

    /** Floating controls drawn over other apps. Never eligible. */
    Overlay,
}

/**
 * Local, remote-free ad configuration. Values favour retention over impressions.
 */
data class AdConfig(
    val bannerSurfaces: Set<AdSurface> = setOf(AdSurface.Home, AdSurface.Workflows, AdSurface.Settings, AdSurface.About),
    /** No interstitial until the user has finished this many runs in total. */
    val graceCompletedRuns: Int = 3,
    /** Completed runs required between two interstitials. */
    val runsBetweenInterstitials: Int = 3,
    val minIntervalBetweenInterstitialsMs: Long = 10 * 60_000L,
    val maxInterstitialsPerDay: Int = 3,
)

/** Current app conditions relevant to ads. */
data class AdContext(
    val adFree: Boolean,
    val automationActive: Boolean,
    val onboardingComplete: Boolean,
    /** From the consent SDK; false until consent information allows requesting ads. */
    val canRequestAds: Boolean,
)

/** Persisted counters used for interstitial frequency capping. */
data class InterstitialCounters(
    val totalCompletedRuns: Int = 0,
    val runsSinceLastInterstitial: Int = 0,
    val lastShownAtMs: Long = 0,
    val shownOnDay: Long = -1,
    val shownTodayCount: Int = 0,
) {
    fun onRunFinished(): InterstitialCounters =
        copy(totalCompletedRuns = totalCompletedRuns + 1, runsSinceLastInterstitial = runsSinceLastInterstitial + 1)

    fun onInterstitialShown(nowMs: Long): InterstitialCounters {
        val today = dayOf(nowMs)
        return copy(
            runsSinceLastInterstitial = 0,
            lastShownAtMs = nowMs,
            shownOnDay = today,
            shownTodayCount = if (shownOnDay == today) shownTodayCount + 1 else 1,
        )
    }

    companion object {
        fun dayOf(nowMs: Long): Long = nowMs / (24L * 60 * 60 * 1000)
    }
}

/** Central decision point for every ad in the app. UI code must ask here instead of deciding itself. */
class AdPolicy(val config: AdConfig = AdConfig()) {

    private fun baseAllowed(ctx: AdContext): Boolean =
        !ctx.adFree && !ctx.automationActive && ctx.onboardingComplete && ctx.canRequestAds

    fun bannerAllowed(surface: AdSurface, ctx: AdContext): Boolean =
        baseAllowed(ctx) && surface in config.bannerSurfaces && surface != AdSurface.Overlay

    /**
     * Interstitials are only considered at a natural completion boundary: the user finished or
     * stopped a run and came back to TapGo. Never before a requested action.
     */
    fun interstitialAllowed(ctx: AdContext, counters: InterstitialCounters, nowMs: Long): Boolean {
        if (!baseAllowed(ctx)) return false
        if (counters.totalCompletedRuns < config.graceCompletedRuns) return false
        if (counters.runsSinceLastInterstitial < config.runsBetweenInterstitials) return false
        if (counters.lastShownAtMs > 0 && nowMs - counters.lastShownAtMs < config.minIntervalBetweenInterstitialsMs) {
            return false
        }
        val todayCount = if (counters.shownOnDay == InterstitialCounters.dayOf(nowMs)) counters.shownTodayCount else 0
        return todayCount < config.maxInterstitialsPerDay
    }
}
