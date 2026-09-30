package io.github.kingofflame.tapgo.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import io.github.kingofflame.tapgo.BuildConfig
import io.github.kingofflame.tapgo.automation.AutomationBridge
import io.github.kingofflame.tapgo.billing.BillingRepository
import io.github.kingofflame.tapgo.core.ads.AdContext
import io.github.kingofflame.tapgo.core.ads.AdPolicy
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Consent + Mobile Ads lifecycle. Every placement decision is delegated to [AdPolicy].
 *
 * - The consent flow and the SDK only start for users without an ad-free entitlement.
 * - Nothing is ever shown in the floating controls or while automation is active.
 * - Debug builds are compiled with Google's test ad unit IDs only.
 */
class AdsManager(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val billing: BillingRepository,
    private val bridge: AutomationBridge,
    val policy: AdPolicy,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val consentInformation: ConsentInformation = UserMessagingPlatform.getConsentInformation(appContext)

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var sdkInitialized = false
    private val _sdkReady = MutableStateFlow(false)

    /** True once consent allows ads and the Mobile Ads SDK finished initializing. */
    val sdkReady: StateFlow<Boolean> = _sdkReady.asStateFlow()
    private var consentRequested = false
    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var interstitialOpportunity = false

    val bannerUnitId: String get() = BuildConfig.ADMOB_BANNER_ID
    val nativeUnitId: String get() = BuildConfig.ADMOB_NATIVE_ID

    /** Release builds without an interstitial unit ID show no interstitials at all. */
    private val interstitialsConfigured: Boolean get() = BuildConfig.ADMOB_INTERSTITIAL_ID.isNotBlank()

    /** Called from the main activity once onboarding is complete. Never on first launch before consent. */
    fun gatherConsent(activity: Activity) {
        if (billing.entitlements.value.adFree || consentRequested) {
            updateConsentState()
            return
        }
        consentRequested = true
        val params = ConsentRequestParameters.Builder().build()
        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { updateConsentState() }
            },
            { updateConsentState() },
        )
        // Consent from a previous session may already allow requests.
        updateConsentState()
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { updateConsentState() }
    }

    private fun updateConsentState() {
        _canRequestAds.value = consentInformation.canRequestAds()
        _privacyOptionsRequired.value = consentInformation.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (_canRequestAds.value && !billing.entitlements.value.adFree) initializeSdk()
    }

    private fun initializeSdk() {
        if (sdkInitialized) return
        sdkInitialized = true
        scope.launch {
            withContext(Dispatchers.IO) { MobileAds.initialize(appContext) {} }
            _sdkReady.value = true
            loadInterstitial()
        }
    }

    fun context(onboardingComplete: Boolean): AdContext = AdContext(
        adFree = billing.entitlements.value.adFree,
        automationActive = bridge.runState.value.isActive || bridge.overlayVisible.value,
        onboardingComplete = onboardingComplete,
        canRequestAds = _canRequestAds.value && _sdkReady.value,
    )

    fun bannerAllowed(surface: AdSurface, onboardingComplete: Boolean): Boolean =
        policy.bannerAllowed(surface, context(onboardingComplete))

    // ---- interstitial ----------------------------------------------------------------------------

    /** A run ended: count it and remember that the next return to the app is a natural break. */
    fun onRunFinished() {
        scope.launch {
            settings.updateInterstitialCounters { it.onRunFinished() }
            interstitialOpportunity = true
        }
    }

    private fun loadInterstitial() {
        if (!interstitialsConfigured) return
        if (interstitial != null || loadingInterstitial || billing.entitlements.value.adFree) return
        loadingInterstitial = true
        InterstitialAd.load(
            appContext,
            BuildConfig.ADMOB_INTERSTITIAL_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    loadingInterstitial = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingInterstitial = false
                }
            },
        )
    }

    /**
     * Called when the user comes back to TapGo. Shows an interstitial only if a run just finished
     * and [AdPolicy] allows it; otherwise does nothing.
     */
    fun maybeShowInterstitial(activity: Activity) {
        if (!interstitialsConfigured) return
        if (!interstitialOpportunity) return
        interstitialOpportunity = false
        scope.launch {
            val onboarding = settings.settings.first().onboardingComplete
            val counters = settings.interstitialCounters.first()
            val now = clock()
            if (!policy.interstitialAllowed(context(onboarding), counters, now)) return@launch
            val ad = interstitial ?: run {
                loadInterstitial()
                return@launch
            }
            interstitial = null
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() = loadInterstitial()
                override fun onAdFailedToShowFullScreenContent(error: AdError) = loadInterstitial()
            }
            settings.updateInterstitialCounters { it.onInterstitialShown(now) }
            ad.show(activity)
        }
    }
}
