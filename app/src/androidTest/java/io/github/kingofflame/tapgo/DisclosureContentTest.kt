package io.github.kingofflame.tapgo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.verticalScroll
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.kingofflame.tapgo.feature.onboarding.DisclosureButtons
import io.github.kingofflame.tapgo.feature.onboarding.DisclosureContent
import io.github.kingofflame.tapgo.ui.theme.TapGoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumented check that the prominent disclosure shows its key statements and both choices. */
@RunWith(AndroidJUnit4::class)
class DisclosureContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun disclosureShowsPurposeAndBothChoices() {
        var result = ""
        compose.setContent {
            TapGoTheme {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                ) {
                    DisclosureContent()
                    DisclosureButtons(accepted = false, onDecline = { result = "declined" }, onAccept = { result = "accepted" })
                }
            }
        }
        compose.onNodeWithText("Accessibility permission").assertIsDisplayed()
        compose.onNodeWithText("Decline").performScrollTo().performClick()
        assertEquals("declined", result)
        compose.onNodeWithText("I agree, continue").performScrollTo().performClick()
        assertEquals("accepted", result)
    }
}
