package com.crystallistings.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.MadeFrom
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.Platform
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking

/** Integration: Mark as sold, editing and undoing a sale, and Delete listing, through the real app and folders. */
@RunWith(AndroidJUnit4::class)
class MarkSoldFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** Closes the app, so it doesn't stay open into the tests that follow and keep them from going idle. */
    @After
    fun close() {
        scenario?.close()
    }

    /** Waits for [text] to show, and returns it; never a Listings filter chip, which may say Sold too. */
    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        val shown = hasText(text, substring = substring) and !isSelectable()
        compose.waitUntil(5_000) { compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodes(shown)[0]
    }

    private fun chip(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun waitUntilGone(text: String, substring: Boolean = false) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isEmpty() }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    /** Makes a listing straight in the app's folders, before the app starts. Returns its id. */
    private fun listing(form: ListingForm, sale: SaleForm? = null): String = onWorkerThread {
        val id = (app.listings.create(form) as SaveResult.Saved).listing.id
        sale?.let { app.listings.markSold(id, it) }
        id
    }

    private fun open(title: String) {
        waitFor(title).performClick()
        waitFor("From bulk purchase")
    }

    private fun tap(text: String) = waitFor(text).performScrollTo().performClick()

    /** Waits for the Mark as sold screen to have read the listing. */
    private fun saleScreen() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Sale price") and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun listingJson(): String =
        File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.readText()

    @Test
    fun markingSoldShowsNetPayoutAndProfitThenTheListingShowsItIsSold() {
        val id = listing(ListingForm("Quartz necklace", price = "24", otherCost = "8"))
        launch()
        open("Quartz necklace")

        tap("Mark as sold")
        saleScreen()

        // Starts from today and the listing's price.
        field("Date sold").assertTextContains(LocalDate.now().toString())
        field("Sale price").assertTextContains("24")
        field("Date sold").performTextClearance()
        field("Date sold").performTextInput("2026-12-20")
        field("Shipping charged to buyer").performTextInput("5.50")
        field("Platform fees").performScrollTo().performTextInput("3.10")
        waitFor("Net payout $26.40").assertIsDisplayed()
        waitFor("Profit $18.40").assertIsDisplayed()
        chip("Facebook Marketplace").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()

        waitFor("Sold Dec 20, 2026 on Facebook Marketplace").assertIsDisplayed()
        waitFor("Net payout $26.40 · Profit $18.40").assertIsDisplayed()
        waitFor("Sold").assertIsDisplayed()
        assertTrue(listingJson(), listingJson().contains("\"platform\": \"facebook\""))
        assertEquals(Platform.FacebookMarketplace, app.listings.get(id)?.sale?.platform)

        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Quartz necklace")
        waitFor("Sold").assertIsDisplayed()
    }

    @Test
    fun markAsSoldSavesWhatSheTypedOnTheListingFirst() {
        listing(ListingForm("Quartz necklace"))
        launch()
        open("Quartz necklace")
        field("Price").performScrollTo().performTextInput("30")

        tap("Mark as sold")
        saleScreen()

        field("Sale price").assertTextContains("30")
    }

    @Test
    fun withNoCostTheFormSaysProfitNeedsOne() {
        listing(ListingForm("Quartz necklace", price = "24"))
        launch()
        open("Quartz necklace")

        tap("Mark as sold")
        saleScreen()

        waitFor("Net payout $24.00").assertIsDisplayed()
        waitFor("Add a cost to the listing to see profit").assertIsDisplayed()
    }

    @Test
    fun aSaleNeedsAPriceAndADate() {
        listing(ListingForm("Quartz necklace"))
        launch()
        open("Quartz necklace")
        tap("Mark as sold")
        saleScreen()
        field("Date sold").performTextClearance()

        compose.onNodeWithText("Save").performClick()

        waitFor("Enter a date like 2026-12-21").assertIsDisplayed()
        waitFor("Enter what it sold for, like 24 or 24.50").assertIsDisplayed()
    }

    @Test
    fun backFromMarkAsSoldLeavesItUnsold() {
        val id = listing(ListingForm("Quartz necklace", price = "24"))
        launch()
        open("Quartz necklace")
        tap("Mark as sold")
        saleScreen()

        compose.onNodeWithContentDescription("Back to listing").performClick()

        waitFor("Mark as sold").assertIsDisplayed()
        assertNull(app.listings.get(id)?.sale)
    }

    @Test
    fun aSaleCanBeEdited() {
        val id = listing(ListingForm("Quartz necklace", price = "24"), SaleForm(date = "2026-12-20", price = "24"))
        launch()
        open("Quartz necklace")

        tap("Edit sale")
        saleScreen()
        field("Date sold").assertTextContains("2026-12-20")
        chip("Etsy").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()

        waitFor("Sold Dec 20, 2026 on Etsy").assertIsDisplayed()
        assertEquals(Platform.Etsy, app.listings.get(id)?.sale?.platform)
    }

    @Test
    fun aSaleCanBeUndone() {
        val id = listing(ListingForm("Quartz necklace", price = "24"), SaleForm(date = "2026-12-20", price = "24"))
        launch()
        open("Quartz necklace")

        tap("Edit sale")
        saleScreen()
        tap("Undo sale")
        waitFor("Undo this sale?")
        compose.onAllNodes(hasText("Undo sale"))[1].performClick()

        waitFor("Mark as sold").assertIsDisplayed()
        waitUntilGone("Sold Dec 20", substring = true)
        assertNull(app.listings.get(id)?.sale)
        assertFalse(listingJson(), listingJson().contains("\"sale\""))
    }

    @Test
    fun theSoldChipShowsOnlySoldListings() {
        listing(ListingForm("Quartz necklace"), SaleForm(date = "2026-12-20", price = "24"))
        listing(ListingForm("Amethyst ring"))
        launch()
        waitFor("Amethyst ring")

        chip("Sold").performClick()

        waitUntilGone("Amethyst ring")
        waitFor("Quartz necklace").assertIsDisplayed()
    }

    @Test
    fun deleteAsksWhetherItSoldAndYesGoesToMarkAsSold() {
        listing(ListingForm("Quartz necklace", price = "24"))
        launch()
        open("Quartz necklace")

        tap("Delete listing")
        waitFor("Was it sold?")
        compose.onNodeWithText("Yes, mark as sold").performClick()
        saleScreen()

        field("Sale price").assertTextContains("24")
    }

    @Test
    fun deleteThenKeepingItToPostLaterLeavesItAsItIs() {
        val id = listing(ListingForm("Quartz necklace"))
        launch()
        open("Quartz necklace")

        tap("Delete listing")
        compose.onNodeWithText("No").performClick()
        waitFor("Keep it to post later?")
        compose.onNodeWithText("Keep it").performClick()

        waitUntilGone("Keep it to post later?")
        waitFor("Delete listing").assertIsDisplayed()
        assertEquals("Quartz necklace", app.listings.get(id)?.title)
    }

    @Test
    fun deletingAnUnsoldListingRemovesItAndGivesItsPieceBack() {
        val purchase = onWorkerThread { (app.purchases.add(PurchaseForm(date = "2026-11-28", itemCost = "240", pieces = "30")) as PurchaseResult.Saved).purchase.id }
        val id = listing(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase(purchase))))
        launch()
        open("Quartz necklace")

        tap("Delete listing")
        compose.onNodeWithText("No").performClick()
        compose.onNodeWithText("Delete it").performClick()

        waitFor("No listings yet", substring = true)
        assertNull(app.listings.get(id))
        assertEquals(emptyMap<String, List<MadeFrom>>(), onWorkerThread { app.listings.madeFrom() })
    }

    @Test
    fun addingAPurchaseToASoldListingLowersItsProfitByItsCost() {
        onWorkerThread { app.purchases.add(PurchaseForm(name = "Bubble wrap", date = "2026-11-28", itemCost = "20", pieces = "100")) }
        listing(ListingForm("Quartz necklace", otherCost = "8"), SaleForm(date = "2026-12-20", price = "24"))
        launch()
        open("Quartz necklace")
        waitFor("Net payout $24.00 · Profit $16.00")

        tap("From bulk purchase")
        waitFor("Bubble wrap, 100 pcs · Alibaba", substring = true).performClick()
        compose.onNodeWithText("Save").performClick()
        waitUntilGone("Save")

        open("Quartz necklace")
        waitFor("Net payout $24.00 · Profit $15.80").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aSoldListingHasNoDeleteUntilItsSaleIsUndone() {
        val id = listing(ListingForm("Quartz necklace"), SaleForm(date = "2026-12-20", price = "24"))
        launch()
        waitFor("Quartz necklace").performClick()
        waitFor("Edit sale").performScrollTo()

        assertEquals(0, compose.onAllNodes(hasText("Delete listing")).fetchSemanticsNodes().size)
        tap("Edit sale")
        saleScreen()
        tap("Undo sale")
        compose.onAllNodes(hasText("Undo sale"))[1].performClick()
        waitFor("Delete listing").assertIsDisplayed()
        assertNull(app.listings.get(id)?.sale)
    }

    @Test
    fun aSaleThatCantBeSavedOrUndoneIsReportedNotThrown() {
        val viewModel = ListingsViewModel(app.listings)

        // Gone from the phone (deleted outside the app) while the sale screen was open.
        assertNull(runBlocking { viewModel.markSold("zzzz", SaleForm(date = "2026-12-20", price = "24")) })
        assertFalse(runBlocking { viewModel.undoSale("zzzz") })
    }
}
