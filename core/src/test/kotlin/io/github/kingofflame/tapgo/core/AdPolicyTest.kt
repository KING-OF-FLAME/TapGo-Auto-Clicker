package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.ads.AdConfig
import io.github.kingofflame.tapgo.core.ads.AdContext
import io.github.kingofflame.tapgo.core.ads.AdPolicy
import io.github.kingofflame.tapgo.core.ads.AdSurface
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdPolicyTest {
    private val policy = AdPolicy(AdConfig())
    private val ok = AdContext(adFree = false, automationActive = false, onboardingComplete = true, canRequestAds = true)

    @Test
    fun `ads only on allowed in-app surfaces`() {
        listOf(AdSurface.Home, AdSurface.Workflows, AdSurface.Settings, AdSurface.About)
            .forEach { assertTrue(policy.bannerAllowed(it, ok), "$it") }
        listOf(AdSurface.Overlay, AdSurface.Disclosure, AdSurface.Onboarding, AdSurface.Paywall, AdSurface.Editor,
            AdSurface.HelpPermissions, AdSurface.QuickSetup, AdSurface.Privacy)
            .forEach { assertFalse(policy.bannerAllowed(it, ok), "$it") }
    }

    @Test
    fun `overlay can never show ads even if misconfigured`() {
        val bad = AdPolicy(AdConfig(bannerSurfaces = AdSurface.entries.toSet()))
        assertFalse(bad.bannerAllowed(AdSurface.Overlay, ok))
    }

    @Test
    fun `entitlement, running automation, onboarding and consent suppress all ads`() {
        listOf(
            ok.copy(adFree = true),
            ok.copy(automationActive = true),
            ok.copy(onboardingComplete = false),
            ok.copy(canRequestAds = false),
        ).forEach { ctx -> assertFalse(policy.bannerAllowed(AdSurface.Home, ctx)) }
    }
}
