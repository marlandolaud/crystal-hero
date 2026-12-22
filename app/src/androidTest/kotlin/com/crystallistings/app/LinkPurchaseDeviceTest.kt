package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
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
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.Supplier
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device or emulator: a listing linked to a bulk purchase takes one of its pieces. */
@RunWith(AndroidJUnit4::class)
class LinkPurchaseDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()

    /** Starts with one purchase and no listings, and ends with neither, so other device tests see a clean app. */
    private val onePurchase = object : ExternalResource() {
        override fun before() {
            clear()
            app.purchases.add(
                PurchaseForm(
                    name = "Quartz points",
                    date = "2026-11-28",
                    supplier = Supplier.Alibaba,
                    itemCost = "240",
                    pieces = "30",
                ),
            )
        }

        override fun after() = clear()

        private fun clear() {
            File(app.filesDir, "Crystals").deleteRecursively()
            File(app.filesDir, "Purchases").deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(onePurchase).around(compose)

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun aListingFromAPurchaseShowsItsPieceCostAndIsListedUnderItOnMoney() {
        waitFor("New listing")
        compose.onNodeWithText("New listing").performClick()
        compose.onNode(hasText("Title") and hasSetTextAction()).performClick().performTextInput("Quartz necklace")
        compose.onNodeWithText("From bulk purchase").performScrollTo().performClick()
        waitFor("(30 left)")
        compose.onNodeWithText("Quartz points, 30 pcs", substring = true).performClick()
        waitFor("Cost (from purchase)")
        compose.onNodeWithText("$8.00").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()

        waitFor("Quartz necklace")
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("29 left")
        compose.onNodeWithText("Listed: Quartz necklace").assertIsDisplayed()
    }
}
