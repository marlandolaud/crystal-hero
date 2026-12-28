package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.Supplier
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device or emulator: a listing made from bulk purchases takes pieces of them. */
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
        waitFor("$8.00 each")
        compose.onNodeWithTag("Total cost").performScrollTo().assertIsDisplayed().assertTextContains("$8.00")
        compose.onNodeWithText("Save").performClick()

        // Back on Listings: its title is on the listing screen too, while that closes.
        waitFor("New listing")
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("29 left")
        compose.onNodeWithText("Listed: Quartz necklace").assertIsDisplayed()
    }

    @Test
    fun aListingFromTwoPurchasesTotalsTheirPieces() {
        app.purchases.add(PurchaseForm(name = "Chains", date = "2026-11-20", itemCost = "15", pieces = "10"))
        waitFor("New listing")
        compose.onNodeWithText("New listing").performClick()
        compose.onNode(hasText("Title") and hasSetTextAction()).performClick().performTextInput("Quartz pendant")
        Espresso.closeSoftKeyboard()
        listOf("Quartz points, 30 pcs", "Chains, 10 pcs").forEach { title ->
            compose.onNodeWithText("From bulk purchase").performScrollTo().performClick()
            waitFor("$title · ")
            compose.onNodeWithText("$title · ", substring = true).performClick()
            waitFor(title)
        }

        compose.onNodeWithContentDescription("One more of Chains, 10 pcs").performScrollTo().performClick()

        // 8.00 + 2 × 1.50
        compose.onNodeWithTag("Total cost").performScrollTo().assertTextContains("$11.00")
        compose.onNodeWithContentDescription("Remove Quartz points, 30 pcs").performScrollTo().performClick()
        compose.onNodeWithTag("Total cost").performScrollTo().assertTextContains("$3.00")
    }
}
