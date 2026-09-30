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
 * Local, remote-free ad configuration. TapGo uses only in-app banner/native placements;
 * there are no interstitial (full-screen) ads.
 */
data class AdConfig(
    val bannerSurfaces: Set<AdSurface> = setOf(AdSurface.Home, AdSurface.Workflows, AdSurface.Settings, AdSurface.About),
)

/** Current app conditions relevant to ads. */
data class AdContext(
    val adFree: Boolean,
    val automationActive: Boolean,
    val onboardingComplete: Boolean,
    /** From the consent SDK; false until consent information allows requesting ads. */
    val canRequestAds: Boolean,
)

/** Central decision point for every ad in the app. UI code must ask here instead of deciding itself. */
class AdPolicy(val config: AdConfig = AdConfig()) {

    fun bannerAllowed(surface: AdSurface, ctx: AdContext): Boolean =
        !ctx.adFree && !ctx.automationActive && ctx.onboardingComplete && ctx.canRequestAds &&
            surface in config.bannerSurfaces && surface != AdSurface.Overlay
}
