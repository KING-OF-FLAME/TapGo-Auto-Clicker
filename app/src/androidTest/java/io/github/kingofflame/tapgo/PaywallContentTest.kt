package io.github.kingofflame.tapgo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.kingofflame.tapgo.billing.BillingStatus
import io.github.kingofflame.tapgo.billing.ProductOffer
import io.github.kingofflame.tapgo.billing.offerKey
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.ProductIds
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.feature.pro.ProContent
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The paywall shows Play's prices and the right state for each kind of owner. */
@RunWith(AndroidJUnit4::class)
class PaywallContentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun offer(id: String, price: String, plan: String? = null) =
        offerKey(id, plan) to ProductOffer(id, id, "", price, plan, if (plan != null) "token-$id-$plan" else null)

    private val products = mapOf(
        offer(ProductIds.PLUS_LIFETIME, "₹79.00"),
        offer(ProductIds.PRO_LIFETIME, "₹149.00"),
        offer(ProductIds.MAX_LIFETIME, "₹249.00"),
        offer(ProductIds.PLUS_SUB, "₹19.00", ProductIds.BASE_PLAN_MONTHLY),
        offer(ProductIds.PRO_SUB, "₹29.00", ProductIds.BASE_PLAN_MONTHLY),
        offer(ProductIds.MAX_SUB, "₹49.00", ProductIds.BASE_PLAN_MONTHLY),
        offer(ProductIds.PLUS_SUB, "₹99.00", ProductIds.BASE_PLAN_YEARLY),
        offer(ProductIds.PRO_SUB, "₹149.00", ProductIds.BASE_PLAN_YEARLY),
        offer(ProductIds.MAX_SUB, "₹249.00", ProductIds.BASE_PLAN_YEARLY),
        offer(ProductIds.AD_PASS_7_DAYS, "₹10.00"),
        offer(ProductIds.REMOVE_ADS_LIFETIME, "₹49.00"),
    )

    private fun show(entitlements: Entitlements, status: BillingStatus = BillingStatus.Ready, onBuy: (String, String?) -> Unit = { _, _ -> }) {
        compose.setContent {
            TapGoTheme { ProContent(entitlements, products, status, pending = false, onBuy = onBuy, onRestore = {}) }
        }
    }

    @Test
    fun freeUserSeesPlayPricesForEveryPeriod() {
        val bought = mutableListOf<Pair<String, String?>>()
        show(Entitlements.Free) { id, plan -> bought += id to plan }
        compose.onNodeWithText("₹149.00 once").performScrollTo().performClick()
        compose.onNodeWithText("Monthly").performScrollTo().performClick()
        compose.onNodeWithText("₹49.00 / month").performScrollTo().performClick()
        compose.onNodeWithText("Yearly").performScrollTo().performClick()
        compose.onNodeWithText("₹99.00 / year").performScrollTo().assertIsDisplayed()
        assertEquals(listOf(ProductIds.PRO_LIFETIME to null, ProductIds.MAX_SUB to ProductIds.BASE_PLAN_MONTHLY), bought)
    }

    @Test
    fun lifetimeOwnerSeesWhatIsTheirsAndCanStillUpgrade() {
        show(Entitlements(lifetimeTier = Tier.Pro))
        compose.onNodeWithText("You have TapGo Pro").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Yours for life").fetchSemanticsNodes().size >= 2)
        compose.onNodeWithText("₹249.00 once").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun subscriberSeesUpgradeAndRenewalSwitch() {
        show(Entitlements(subscriptionTier = Tier.Pro))
        compose.onNodeWithText("Monthly").performScrollTo().performClick()
        compose.onNodeWithText("Your subscription").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Upgrade · ₹49.00 / month").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Switch at renewal · ₹19.00 / month").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun redundantSubscriptionAndUnavailableBillingAreExplained() {
        show(Entitlements(lifetimeTier = Tier.Max, subscriptionTier = Tier.Plus), BillingStatus.Unavailable("Google Play Billing is not available on this device or account."))
        compose.onNodeWithText("You have a subscription you don't need").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Google Play isn't available").performScrollTo().assertIsDisplayed()
    }
}
