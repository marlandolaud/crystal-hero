package com.crystallistings.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.Supplier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Integration: linking listings to bulk purchases through the real app, folders and Room index. */
@RunWith(AndroidJUnit4::class)
class LinkPurchaseFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onAllNodes(hasText(text, substring = substring))[0]
    }

    private fun waitUntilGone(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    /** Logs a purchase straight into the app's purchases, as if she had added it on Money. Returns its id. */
    private fun logPurchase(form: PurchaseForm): String =
        (app.purchases.add(form) as PurchaseResult.Saved).purchase.id

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Alibaba,
        itemCost = "240",
        pieces = "30",
    )

    private fun newListing(title: String) {
        waitFor("New listing").performClick()
        field("Title").performTextInput(title)
    }

    /** Opens From bulk purchase and picks the choice that starts with [label]. */
    private fun pick(label: String) {
        waitFor("From bulk purchase").performScrollTo().performClick()
        waitFor(label, substring = true).performClick()
    }

    private fun save() {
        compose.onNodeWithText("Save").performClick()
        waitUntilGone("Save")
    }

    /** The one listing's listing.json, as saved in its folder. */
    private fun listingJson(): String =
        File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.readText()

    @Test
    fun pickingAPurchaseLinksTheListingAndShowsItsPieceCost() {
        val id = logPurchase(quartz)
        newListing("Quartz necklace")

        pick("Quartz points, 30 pcs · Alibaba")

        waitFor("Cost (from purchase)").assertIsDisplayed()
        waitFor("$8.00").assertIsDisplayed()
        save()
        assertTrue(listingJson(), listingJson().contains("\"purchase\": \"$id\""))
        assertTrue(listingJson(), listingJson().contains("\"cost\": 8.00"))
    }

    @Test
    fun notFromABulkPurchaseKeepsTheCostSheTypes() {
        logPurchase(quartz)
        newListing("Amethyst ring")

        waitFor("Not from a bulk purchase (enter cost)").assertIsDisplayed()
        field("Cost").performTextInput("6.50")
        save()

        assertTrue(listingJson(), listingJson().contains("\"cost\": 6.50"))
        assertTrue(listingJson(), !listingJson().contains("\"purchase\""))
    }

    @Test
    fun aCostThatIsntMoneyIsRefused() {
        newListing("Amethyst ring")
        field("Cost").performTextInput("lots")
        compose.onNodeWithText("Save").performClick()

        waitFor("Enter a cost like 8 or 8.50").assertIsDisplayed()
    }

    @Test
    fun newBulkPurchaseReturnsToTheListingWithTheNewPurchasePicked() {
        newListing("Quartz necklace")
        field("Price").performTextInput("24")

        pick("New bulk purchase")
        waitFor("Item cost")
        field("Name").performTextInput("Quartz points")
        field("Item cost").performTextInput("240")
        field("Pieces").performScrollTo().performTextInput("30")
        compose.onNodeWithText("Save").performClick()

        waitFor("Quartz points, 30 pcs", substring = true).assertIsDisplayed()
        waitFor("$8.00").assertIsDisplayed()
        field("Title").assertTextContains("Quartz necklace")
        field("Price").assertTextContains("24")
        save()
        val purchase = app.purchases.all().single()
        assertTrue(listingJson(), listingJson().contains("\"purchase\": \"${purchase.id}\""))
    }

    @Test
    fun backingOutOfNewBulkPurchaseKeepsWhatWasPicked() {
        logPurchase(quartz)
        newListing("Quartz necklace")
        pick("Quartz points, 30 pcs")

        pick("New bulk purchase")
        compose.onNodeWithContentDescription("Back to listing").performClick()

        waitFor("Quartz points, 30 pcs", substring = true).assertIsDisplayed()
        assertEquals(1, app.purchases.all().size)
    }

    @Test
    fun aLinkedListingOpensWithItsPurchaseAndCanBeUnlinked() {
        logPurchase(quartz)
        newListing("Quartz necklace")
        pick("Quartz points, 30 pcs")
        save()

        waitFor("Quartz necklace").performClick()
        waitFor("Quartz points, 30 pcs · Alibaba · Nov 28 (29 left)", substring = true).assertIsDisplayed()
        waitFor("$8.00").assertIsDisplayed()
        pick("Not from a bulk purchase")
        field("Cost").performTextInput("5")
        save()

        // Only what she typed: the piece cost it had isn't carried over as a typed cost.
        assertTrue(listingJson(), Regex("\"cost\": 5\\s*[,}]").containsMatchIn(listingJson()))
        assertTrue(listingJson(), !listingJson().contains("\"purchase\""))
    }

    private fun assertNotOffered(label: String) = assertTrue(
        "$label is offered",
        compose.onAllNodes(hasText(label, substring = true)).fetchSemanticsNodes().isEmpty(),
    )

    @Test
    fun aUsedUpPurchaseIsNotOfferedToANewListingButStaysOnTheListingMadeFromIt() {
        logPurchase(quartz.copy(pieces = "1"))
        logPurchase(PurchaseForm(date = "2026-10-14", supplier = Supplier.Ebay, itemCost = "77.50", pieces = "5"))
        newListing("Quartz necklace")
        pick("Quartz points, 1 pc")
        save()

        newListing("Quartz pendant")
        waitFor("From bulk purchase").performScrollTo().performClick()
        // The purchase with pieces left shows the choices have loaded.
        waitFor("5 pcs · eBay", substring = true).assertIsDisplayed()
        assertNotOffered("Quartz points, 1 pc")
        compose.onAllNodes(hasText("Not from a bulk purchase", substring = true)).onLast().performClick()
        compose.onNodeWithContentDescription("Back").performClick()

        waitFor("Quartz necklace").performClick()
        waitFor("Quartz points, 1 pc · Alibaba · Nov 28 (0 left)", substring = true).assertIsDisplayed()
        waitFor("$240.00").assertIsDisplayed()
    }

    @Test
    fun unlinkingTheListingMadeFromAUsedUpPurchaseOffersItAgain() {
        logPurchase(quartz.copy(pieces = "1"))
        newListing("Quartz necklace")
        pick("Quartz points, 1 pc")
        save()
        waitFor("Quartz necklace").performClick()
        pick("Not from a bulk purchase")
        save()

        newListing("Quartz pendant")
        pick("Quartz points, 1 pc · Alibaba · Nov 28 (1 left)")

        waitFor("$240.00").assertIsDisplayed()
    }

    @Test
    fun moneyListsTheListingsMadeFromEachPurchaseAndThePiecesLeft() {
        logPurchase(quartz)
        newListing("Quartz necklace")
        pick("Quartz points, 30 pcs")
        save()

        compose.onNodeWithContentDescription("Money and profit").performClick()

        waitFor("29 left", substring = true).assertIsDisplayed()
        waitFor("Quartz necklace", substring = true).assertIsDisplayed()
    }
}
