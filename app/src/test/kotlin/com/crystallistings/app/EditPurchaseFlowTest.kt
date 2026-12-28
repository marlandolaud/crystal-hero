package com.crystallistings.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.Purchase
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.Receipt
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Supplier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import kotlin.concurrent.thread

/** Integration: editing a saved purchase from Money through the real app, with purchases and listings as real folders. */
@RunWith(AndroidJUnit4::class)
class EditPurchaseFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Ebay,
        itemCost = "200",
        shipping = "40",
        duties = "1.50",
        salesTax = "2.25",
        pieces = "30",
        notes = "Order 1234",
        costPerPiece = "",
    )

    private fun waitForDescription(description: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onAllNodes(hasText(text, substring = substring))[0]
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun retype(label: String, text: String) =
        field(label).performScrollTo().apply { performTextClearance() }.performTextInput(text)

    /** Logs a purchase straight into the app's purchases, as if she had added it on Money. */
    private fun logPurchase(form: PurchaseForm = quartz, receipt: Boolean = false): Purchase =
        (app.purchases.add(form, if (receipt) Receipt("png") { it.writeBytes(receiptPng) } else null) as PurchaseResult.Saved).purchase

    /** Runs [work] off the main thread, as Room requires, and waits for it. */
    private fun <T> offMain(work: () -> T): T {
        var result: Result<T>? = null
        thread { result = runCatching(work) }.join()
        return checkNotNull(result).getOrThrow()
    }

    private fun listingFrom(purchase: Purchase, title: String, sold: Boolean = false): String {
        val listings = app.listings
        return offMain {
            val id = (listings.create(ListingForm(title, purchases = listOf(PickedPurchase(purchase.id)))) as SaveResult.Saved).listing.id
            if (sold) listings.markSold(id, SaleForm(date = "2026-12-20", price = "30"))
            id
        }
    }

    private fun costOf(listing: String) = app.listings.get(listing)?.cost

    /** Opens Money, then purchase [title] on it. */
    private fun openPurchase(title: String = "Quartz points, 30 pcs") {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor(title).performClick()
        waitFor("Edit purchase")
    }

    private fun save() = compose.onNodeWithText("Save").performClick()

    @Test
    fun tappingAPurchaseOpensEditPurchaseFilledInWithEverySavedField() {
        logPurchase(quartz.copy(costPerPiece = "9.50"), receipt = true)

        openPurchase()

        field("Name").assertTextContains("Quartz points")
        field("Date bought").assertTextContains("2026-11-28")
        field("Item cost").assertTextContains("200")
        field("Shipping").assertTextContains("40")
        field("Import duties or customs fees").assertTextContains("1.50")
        field("Sales tax").assertTextContains("2.25")
        field("Pieces").assertTextContains("30")
        field("Cost per piece").assertTextContains("9.50")
        field("Notes").assertTextContains("Order 1234")
        waitForDescription("Receipt")
        compose.onNodeWithContentDescription("Receipt").performScrollTo().assertIsDisplayed()
        waitFor("Total $243.75", substring = true)
    }

    @Test
    fun backLeavesThePurchaseAsItWas() {
        val purchase = logPurchase()
        openPurchase()
        retype("Shipping", "70")

        compose.onNodeWithContentDescription("Back to money").performClick()

        waitFor("Bulk purchases")
        compose.onNodeWithText("$243.75").assertIsDisplayed()
        assertEquals(purchase, app.purchases.get(purchase.id))
    }

    @Test
    fun aSavedEditShowsOnMoneyAndGivesTheListingsMadeFromItTheNewPieceCost() {
        val purchase = logPurchase()
        val pendant = listingFrom(purchase, "Quartz pendant")
        val necklace = listingFrom(purchase, "Quartz necklace", sold = true)
        openPurchase()

        retype("Shipping", "70")
        save()

        waitFor("$273.75")
        waitFor("$9.13 each · 28 left", substring = true)
        assertEquals(BigDecimal("9.13"), costOf(pendant))
        assertEquals(BigDecimal("9.13"), costOf(necklace))
    }

    @Test
    fun thePiecesFieldSaysHowManyListingsAreMadeFromThePurchase() {
        val purchase = logPurchase()
        listingFrom(purchase, "Quartz pendant")
        listingFrom(purchase, "Quartz necklace")

        openPurchase()

        waitFor("2 listings are made from this purchase").assertIsDisplayed()
    }

    @Test
    fun fewerPiecesThanItsListingsIsRefusedWithWhy() {
        val purchase = logPurchase()
        listingFrom(purchase, "Quartz pendant")
        listingFrom(purchase, "Quartz necklace")
        openPurchase()

        retype("Pieces", "1")
        save()

        waitFor("2 listings are made from this purchase, so it needs at least 2 pieces").assertIsDisplayed()
        assertEquals(purchase, app.purchases.get(purchase.id))
    }

    @Test
    fun aListingUsingSeveralPiecesIsCountedByPieces() {
        val purchase = logPurchase()
        val listings = app.listings
        offMain { listings.create(ListingForm("Beaded bracelet", purchases = listOf(PickedPurchase(purchase.id, 6)))) }
        openPurchase()
        waitFor("6 pieces are used in 1 listing").performScrollTo().assertIsDisplayed()

        retype("Pieces", "5")
        save()

        waitFor("6 pieces are used in 1 listing, so it needs at least 6 pieces").assertIsDisplayed()
    }

    @Test
    fun aNewPieceCostSaysWhatSavingWillUpdate() {
        val purchase = logPurchase()
        listingFrom(purchase, "Quartz pendant")
        listingFrom(purchase, "Quartz necklace", sold = true)
        openPurchase()
        compose.onNodeWithText("Saving updates", substring = true).assertDoesNotExist()

        retype("Shipping", "70")

        waitFor("Saving updates the cost of 2 listings, 1 of them sold").assertIsDisplayed()
    }

    @Test
    fun aReceiptCanBeRemoved() {
        val purchase = logPurchase(receipt = true)
        openPurchase()

        compose.onNodeWithText("Remove receipt").performScrollTo().performClick()
        waitFor("No receipt yet")
        save()

        waitFor("Bulk purchases")
        compose.waitUntil(5_000) { app.purchases.get(purchase.id)?.receipt == null }
        assertNull(app.purchases.receiptFile(purchase))
    }

    @Test
    fun addPurchaseIsStillTitledAddPurchase() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Add purchase").performClick()

        waitFor("Item cost")
        compose.onNodeWithText("Edit purchase").assertDoesNotExist()
        compose.onNodeWithText("Remove receipt").assertDoesNotExist()
    }

    @Test
    fun theSavedReceiptOpensFullScreenAndClosesBackToTheForm() {
        logPurchase(receipt = true)
        openPurchase()
        retype("Shipping", "70")
        waitForDescription("Receipt")

        compose.onNodeWithContentDescription("Receipt").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Close receipt").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithContentDescription("Close receipt").assertDoesNotExist()
        // Still scrolled down to the receipt, with what she typed.
        compose.onNodeWithContentDescription("Receipt").assertIsDisplayed()
        field("Shipping").assertTextContains("70")
    }

    @Test
    fun aSavedReceiptMissingFromThePhoneSaysItCantBeShown() {
        val purchase = logPurchase(receipt = true)
        app.purchases.receiptFile(purchase)!!.delete()

        openPurchase()

        waitFor("Receipt can't be shown").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Change receipt").assertIsDisplayed()
    }
}
