package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.ads.AdConfig
import io.github.kingofflame.tapgo.core.ads.AdContext
import io.github.kingofflame.tapgo.core.ads.AdPolicy
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.core.ads.InterstitialCounters
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdPolicyTest {
    private val policy = AdPolicy(AdConfig())
    private val ok = AdContext(adFree = false, automationActive = false, onboardingComplete = true, canRequestAds = true)
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day + 12 * 60 * 60 * 1000

    private fun ready() = InterstitialCounters(totalCompletedRuns = 10, runsSinceLastInterstitial = 5)

    @Test
    fun `banner only on allowed surfaces`() {
        assertTrue(policy.bannerAllowed(AdSurface.Home, ok))
        listOf(AdSurface.Overlay, AdSurface.Disclosure, AdSurface.Onboarding, AdSurface.Paywall, AdSurface.Editor, AdSurface.HelpPermissions)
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
        ).forEach { ctx ->
            assertFalse(policy.bannerAllowed(AdSurface.Home, ctx))
            assertFalse(policy.interstitialAllowed(ctx, ready(), now))
        }
    }

    @Test
    fun `grace period for new users`() {
        assertFalse(policy.interstitialAllowed(ok, InterstitialCounters(totalCompletedRuns = 2, runsSinceLastInterstitial = 2), now))
        assertTrue(policy.interstitialAllowed(ok, ready(), now))
    }

    @Test
    fun `runs between interstitials and time interval are respected`() {
        val shown = ready().onInterstitialShown(now)
        assertFalse(policy.interstitialAllowed(ok, shown, now + 1))
        val threeRunsLater = shown.onRunFinished().onRunFinished().onRunFinished()
        assertFalse(policy.interstitialAllowed(ok, threeRunsLater, now + 60_000))
        assertTrue(policy.interstitialAllowed(ok, threeRunsLater, now + 11 * 60_000))
    }

    @Test
    fun `daily cap resets the next day`() {
        var c = ready()
        repeat(3) { i -> c = c.onInterstitialShown(now + i * 20 * 60_000L).copy(runsSinceLastInterstitial = 10) }
        assertEquals(3, c.shownTodayCount)
        assertFalse(policy.interstitialAllowed(ok, c, now + 3 * 20 * 60_000L))
        assertTrue(policy.interstitialAllowed(ok, c, now + day))
    }
}
