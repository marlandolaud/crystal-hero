package com.crystallistings.app.money

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.MadeFrom
import com.crystallistings.domain.Platform
import com.crystallistings.domain.PurchaseErrors
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import com.crystallistings.domain.Sale
import com.crystallistings.domain.UsedPurchase
import com.crystallistings.domain.moneyTotals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Integration: editing a saved purchase through the Money view model, over purchases in a real (temporary) folder. */
@RunWith(AndroidJUnit4::class)
class EditPurchaseViewModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val purchases by lazy { Purchases(folder.root, Clock.systemUTC()) }

    /** $240 over 30 pieces: $8.00 each. */
    private val form = PurchaseForm(name = "Quartz points", date = "2026-11-28", itemCost = "200", shipping = "40", pieces = "30")

    private fun listing(id: String, sold: Boolean = false) = Listing(
        id = id,
        title = "Listing $id",
        description = "",
        price = null,
        createdAt = Instant.parse("2026-12-01T12:00:00Z"),
        photos = emptyList(),
        status = ListingStatus.Draft,
        purchases = listOf(UsedPurchase("linked", 1, BigDecimal("8.00"))),
        sale = if (sold) Sale(LocalDate.parse("2026-12-10"), Platform.Depop, BigDecimal("30"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO) else null,
    )

    private val queued = mutableListOf<String>()
    private val costChanges = mutableListOf<Pair<String, BigDecimal>>()
    private var made = listOf(listing("a1b2"), listing("c3d4", sold = true))
    private var piecesEach = 1
    private val receipts = mutableMapOf<Uri, String>()

    private fun money() = MoneyViewModel(
        purchases,
        receiptFrom = { uri -> Receipt("jpg") { it.writeText(receipts.getValue(uri)) } },
        madeFrom = { purchases.all().associate { it.id to made.map { listing -> MadeFrom(listing.title, piecesEach) } } },
        years = { listOf(2026) },
        totals = { year -> moneyTotals(emptyList(), year, LocalDate.parse("2026-12-22"), ZoneOffset.UTC).copy(profit = "${costChanges.size} changes") },
        sendPurchase = { queued += it; true },
        listingsFrom = { made },
        changePieceCost = { id, cost -> costChanges += id to cost; made.size },
        io = Dispatchers.Unconfined,
    )

    private fun saved(receipt: String? = null) =
        (purchases.add(form, receipt?.let { bytes -> Receipt("jpg") { it.writeText(bytes) } }) as PurchaseResult.Saved).purchase

    @Test
    fun editingAPurchaseOpensItWithHowManyListingsAreMadeFromItAndHowManySold() = runBlocking {
        val purchase = saved()

        assertEquals(PurchaseEditing(purchase, linked = 2, sold = 1), money().editing(purchase.id))
    }

    @Test
    fun editingAPurchaseOpensItWithItsReceiptToShow() = runBlocking {
        val purchase = saved(receipt = "receipt bytes")

        val receipt = money().editing(purchase.id)?.receipt

        assertEquals("receipt bytes", receipt?.readText())
    }

    @Test
    fun aReceiptMissingFromThePhoneIsStillOneToShow() = runBlocking {
        val purchase = saved(receipt = "receipt bytes")
        purchases.receiptFile(purchase)!!.delete()

        val receipt = money().editing(purchase.id)?.receipt

        // The form shows it can't be shown, rather than that there is none.
        assertNotNull(receipt)
        assertFalse(receipt!!.exists())
    }

    @Test
    fun aPurchaseWithoutAReceiptHasNoneToShow() = runBlocking {
        val purchase = saved()

        assertNull(money().editing(purchase.id)?.receipt)
    }

    @Test
    fun aPurchaseNoLongerOnThePhoneCantBeEdited() = runBlocking {
        assertNull(money().editing("gone"))
    }

    @Test
    fun aSavedEditIsQueuedForTheShareAndItsPieceCostGoesToTheListingsMadeFromIt() = runBlocking {
        val purchase = saved()
        val money = money()

        val result = money.update(purchase.id, form.copy(shipping = "70"), picked = null, removed = false)

        assertEquals(BigDecimal("270"), (result as PurchaseResult.Saved).purchase.total)
        assertEquals(listOf(purchase.id), queued)
        assertEquals(listOf(purchase.id to BigDecimal("9.00")), costChanges)
        assertEquals("$270.00", money.summaries.value?.single()?.total)
        // The totals are read again, so a sold listing's new cost shows in the profit.
        assertEquals("1 changes", money.year.value?.totals?.profit)
    }

    @Test
    fun fewerPiecesThanItsListingsIsRefusedAndNothingIsQueuedOrChanged() = runBlocking {
        val purchase = saved()

        val result = money().update(purchase.id, form.copy(pieces = "1"), picked = null, removed = false)

        assertEquals(
            PurchaseResult.Invalid(PurchaseErrors(pieces = "2 listings are made from this purchase, so it needs at least 2 pieces")),
            result,
        )
        assertEquals(emptyList<String>(), queued)
        assertEquals(emptyList<Any>(), costChanges)
        assertEquals(purchase, purchases.get(purchase.id))
    }

    @Test
    fun listingsUsingSeveralPiecesEachAreCountedByPiecesToo() = runBlocking {
        val purchase = saved()
        piecesEach = 3

        assertEquals(PurchaseEditing(purchase, linked = 2, sold = 1, pieces = 6), money().editing(purchase.id))
        assertEquals(
            PurchaseResult.Invalid(PurchaseErrors(pieces = "6 pieces are used in 2 listings, so it needs at least 6 pieces")),
            money().update(purchase.id, form.copy(pieces = "5"), picked = null, removed = false),
        )
    }

    @Test
    fun aPickedReceiptReplacesTheOldOne() = runBlocking {
        val purchase = saved(receipt = "old")
        val picked = Uri.parse("content://media/picker/0/7")
        receipts[picked] = "new"

        money().update(purchase.id, form, picked = picked, removed = false)

        assertEquals("new", purchases.receiptFile(purchases.get(purchase.id)!!)?.readText())
    }

    @Test
    fun aRemovedReceiptIsGone() = runBlocking {
        val purchase = saved(receipt = "old")

        money().update(purchase.id, form, picked = null, removed = true)

        assertNull(purchases.get(purchase.id)?.receipt)
        assertEquals(listOf("purchase.json"), folder.root.listFiles()!!.single().list()!!.filterNot { it.startsWith(".") })
    }

    @Test
    fun aReceiptThatCantBeReadSavesNothing() = runBlocking {
        val purchase = saved(receipt = "old")
        val money = MoneyViewModel(
            purchases,
            receiptFrom = { Receipt("jpg") { throw SecurityException("No permission to read $it") } },
            sendPurchase = { queued += it; true },
            io = Dispatchers.Unconfined,
        )

        assertNull(money.update(purchase.id, form.copy(notes = "changed"), Uri.parse("content://media/picker/0/1"), removed = false))
        assertEquals(purchase, purchases.get(purchase.id))
        assertEquals(emptyList<String>(), queued)
    }
}
