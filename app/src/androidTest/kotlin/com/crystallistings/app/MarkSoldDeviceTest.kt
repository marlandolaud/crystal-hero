package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device or emulator: marking a listing sold, editing the sale, then undoing it. */
@RunWith(AndroidJUnit4::class)
class MarkSoldDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()

    /** Starts with one unsold listing costing $8, and ends with none, so other device tests see a clean app. */
    private val oneListing = object : ExternalResource() {
        override fun before() {
            clear()
            app.listings.create(ListingForm("Quartz necklace", price = "24", otherCost = "8"))
        }

        override fun after() = clear()

        private fun clear() {
            File(app.filesDir, "Crystals").deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(oneListing).around(compose)

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text, substring = true) and !isSelectable()).fetchSemanticsNodes().isNotEmpty()
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun tap(text: String) {
        waitFor(text)
        compose.onNode(hasText(text) and !isSelectable()).performScrollTo().performClick()
    }

    @Test
    fun aListingIsMarkedSoldThenItsSaleIsEditedAndUndone() {
        waitFor("Quartz necklace")
        compose.onNodeWithText("Quartz necklace").performClick()

        tap("Mark as sold")
        waitFor("Sale price")
        field("Date sold").performTextClearance()
        field("Date sold").performTextInput("2026-12-20")
        field("Platform fees").performScrollTo().performTextInput("3")
        waitFor("Net payout $21.00")
        compose.onNodeWithText("Profit $13.00").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()

        waitFor("Sold Dec 20, 2026 on Depop")
        compose.onNodeWithText("Net payout $21.00 · Profit $13.00").performScrollTo().assertIsDisplayed()

        tap("Edit sale")
        waitFor("Sale price")
        compose.onNode(hasText("Etsy") and isSelectable()).performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        waitFor("Sold Dec 20, 2026 on Etsy")

        tap("Edit sale")
        tap("Undo sale")
        waitFor("Undo this sale?")
        compose.onAllNodes(hasText("Undo sale"))[1].performClick()
        waitFor("Mark as sold")

        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("On phone")
    }
}
