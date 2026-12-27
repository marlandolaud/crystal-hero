package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI test on a real device: setting her sales tax rate in the dialog on the purchase form, which fills in the tax. */
@RunWith(AndroidJUnit4::class)
class SalesTaxDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** Each test starts and ends with no rate: app data survives reinstalls, so an earlier run could leave one. */
    @Before
    @After
    fun forgetTheRate() {
        ApplicationProvider.getApplicationContext<CrystalApplication>().settings.salesTaxRate = null
    }

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    @Test
    fun aRateSetFromTheFormFillsInTheTax() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Add purchase")
        compose.onNodeWithText("Add purchase").performClick()
        waitFor("Item cost")
        field("Item cost").performScrollTo().performClick().performTextInput("180")

        // The keyboard sliding in can move the button between the scroll and the tap, so tap until the dialog opens.
        compose.waitUntil(5_000) {
            compose.onNodeWithText("Set tax rate").performScrollTo().performClick()
            compose.onAllNodes(hasText("Save rate")).fetchSemanticsNodes().isNotEmpty()
        }
        field("Sales tax rate").performTextInput("8.25")
        compose.onNodeWithText("Save rate").assertIsDisplayed().performClick()

        waitFor("Total $194.85")
        compose.onNodeWithText("Fill 8.25%").performScrollTo().assertIsDisplayed()
        field("Sales tax").assertTextContains("14.85")
    }
}
