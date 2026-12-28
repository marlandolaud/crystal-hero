package com.crystallistings.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Mark as sold: recording what a listing sold for, changing it, undoing it; and deleting a listing. */
class MarkSoldTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val ids = ArrayDeque(listOf("a1b2", "c3d4", "e5f6"))
    private val now = Instant.parse("2026-12-21T15:30:00Z")

    private val listings by lazy {
        Listings(
        root = root,
        index = index,
        clock = Clock.fixed(now, ZoneId.of("America/New_York")),
        newId = { ids.removeFirst() },
        pieceCost = { if (it == "p1q2") BigDecimal("8.00") else null },
        )
    }

    private val depopSale = SaleForm(
        date = "2026-12-20",
        platform = Platform.Depop,
        price = "24.00",
        shippingCharged = "5.5",
        fees = "3.10",
        shippingPaid = "",
    )

    private fun created(form: ListingForm = ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2")))) =
        (listings.create(form) as SaveResult.Saved).listing

    private fun sold(result: SaleResult) = (result as SaleResult.Saved).listing

    private fun listingJson(): JsonObject =
        Json.parseToJsonElement(root.walk().first { it.name == "listing.json" }.readText()).jsonObject

    @Test
    fun `marking a listing sold records the sale in listing json and the index`() {
        val listing = created()

        val marked = sold(listings.markSold(listing.id, depopSale))

        val sale = Sale(
            date = LocalDate.parse("2026-12-20"),
            platform = Platform.Depop,
            price = BigDecimal("24.00"),
            shippingCharged = BigDecimal("5.5"),
            fees = BigDecimal("3.10"),
            shippingPaid = BigDecimal.ZERO,
        )
        assertEquals(listing.copy(sale = sale), marked)
        assertEquals(marked, listings.get(listing.id))
        assertEquals(listOf(marked), index.all())
        assertEquals(
            """{"date":"2026-12-20","platform":"depop","price":24.00,"shippingCharged":5.5,"fees":3.10,"shippingPaid":0}""",
            listingJson()["sale"].toString(),
        )
    }

    @Test
    fun `a listing never sold has no sale in its listing json`() {
        created()

        assertNull(listingJson()["sale"])
    }

    @Test
    fun `the sale survives a rebuild of the index from the folders`() {
        val marked = sold(listings.markSold(created().id, depopSale))
        index.replaceAll(emptyList())

        listings.rebuildIndex()

        assertEquals(listOf(marked), index.all())
    }

    @Test
    fun `a sale needs a date and a price, and any other amount must be money`() {
        val listing = created()

        val result = listings.markSold(listing.id, SaleForm(date = "Dec 20", price = "", shippingCharged = "five", fees = "1.234", shippingPaid = "x"))

        assertEquals(
            SaleResult.Invalid(
                SaleErrors(
                    date = "Enter a date like 2026-12-21",
                    price = "Enter what it sold for, like 24 or 24.50",
                    shippingCharged = "Enter an amount like 12 or 12.50",
                    fees = "Enter an amount like 12 or 12.50",
                    shippingPaid = "Enter an amount like 12 or 12.50",
                ),
            ),
            result,
        )
        assertEquals(listing, listings.get(listing.id))
    }

    @Test
    fun `a sale form with only its date and price is fine`() {
        val listing = created()

        val marked = sold(listings.markSold(listing.id, SaleForm(date = "2026-12-20", price = "$ 30")))

        assertEquals(BigDecimal("30"), marked.sale?.price)
        assertEquals(BigDecimal("30"), marked.sale?.netPayout)
    }

    @Test
    fun `marking it sold again changes the sale`() {
        val listing = created()
        listings.markSold(listing.id, depopSale)

        val changed = sold(listings.markSold(listing.id, depopSale.copy(platform = Platform.Etsy, price = "26")))

        assertEquals(Platform.Etsy, changed.sale?.platform)
        assertEquals(BigDecimal("26"), listings.get(listing.id)?.sale?.price)
    }

    @Test
    fun `undoing a sale leaves the listing as it was before`() {
        val listing = created()
        listings.markSold(listing.id, depopSale)

        val undone = listings.undoSale(listing.id)

        assertEquals(listing, undone)
        assertEquals(listing, listings.get(listing.id))
        assertEquals(listOf(listing), index.all())
        assertNull(listingJson()["sale"])
    }

    @Test
    fun `saving the listing form keeps its sale`() {
        val listing = created()
        listings.markSold(listing.id, depopSale)

        val saved = (listings.update(listing.id, ListingForm("Quartz pendant", purchases = listOf(PickedPurchase("p1q2")))) as SaveResult.Saved).listing

        assertEquals(Platform.Depop, saved.sale?.platform)
    }

    @Test
    fun `a sold listing shows as Sold on Listings, and only the Sold chip keeps it`() {
        val sold = created(ListingForm("Quartz necklace"))
        val kept = created(ListingForm("Amethyst ring"))
        listings.markSold(sold.id, depopSale)

        assertEquals(listOf("Amethyst ring" to "On phone", "Quartz necklace" to "Sold"), listings.summaries().map { it.title to it.status })
        assertEquals(listOf("Quartz necklace"), listings.summaries(Search(filter = StatusFilter.Sold)).map { it.title })
        assertEquals(listOf("Amethyst ring"), listings.summaries(Search(filter = StatusFilter.OnPhone)).map { it.title })
        assertEquals(kept.id, listings.summaries(Search(filter = StatusFilter.OnPhone)).single().id)
    }

    @Test
    fun `the Sold chip says when no listing has sold`() {
        assertEquals(ListingsView.NoMatches("No listings sold"), listingsView(emptyList(), Search(filter = StatusFilter.Sold)))
    }

    @Test
    fun `a sold listing on the share is kept out of On share`() {
        val listing = created()
        listings.markUploaded(listing.id, now)
        listings.markSold(listing.id, depopSale)

        assertEquals(emptyList<ListingSummary>(), listings.summaries(Search(filter = StatusFilter.OnShare)))
    }

    @Test
    fun `deleting a listing removes its folder and its index row`() {
        val gone = created(ListingForm("Quartz necklace"))
        val kept = created(ListingForm("Amethyst ring"))

        listings.delete(gone.id)

        assertNull(listings.get(gone.id))
        assertEquals(listOf(kept), index.all())
        assertFalse(root.walk().any { it.name.contains(gone.id) })
        assertTrue(root.walk().any { it.name.contains(kept.id) })
    }

    @Test
    fun `a deleted listing gives its piece back to its purchase`() {
        val listing = created()
        assertEquals(mapOf("p1q2" to listOf(MadeFrom("Quartz necklace"))), listings.madeFrom())

        listings.delete(listing.id)

        assertEquals(emptyMap<String, List<String>>(), listings.madeFrom())
    }

    @Test
    fun `a sold listing can't be deleted until its sale is undone`() {
        val listing = created()
        val marked = sold(listings.markSold(listing.id, depopSale))

        assertThrows<IllegalStateException> { listings.delete(listing.id) }

        assertEquals(marked, listings.get(listing.id))
        assertEquals(listOf(marked), index.all())
        listings.undoSale(listing.id)
        listings.delete(listing.id)
        assertNull(listings.get(listing.id))
    }

    @Test
    fun `a listing not on the phone can't be marked sold, undone or deleted`() {
        assertThrows<IllegalStateException> { listings.markSold("zzzz", depopSale) }
        assertThrows<IllegalStateException> { listings.undoSale("zzzz") }
        assertThrows<IllegalStateException> { listings.delete("zzzz") }
    }

    @Test
    fun `the money totals count the sales and unsold stock of the listings on the phone`() {
        val sold = created()
        created(ListingForm("Amethyst cluster", purchases = listOf(PickedPurchase("p1q2"))))
        listings.markSold(sold.id, depopSale)

        val totals = listings.moneyTotals(2026)

        // 24.00 + 5.50 − 3.10 − 8.00; the other listing is a piece still on hand.
        assertEquals("$18.40", totals.profit)
        assertEquals("Unsold stock on hand: $8.00 at cost", totals.unsoldStock)
        assertEquals(listOf(2026), listings.moneyYears())
    }

    @Test
    fun `the money totals take the year from the clock where she is`() {
        // 01:00 UTC on Jan 1 2027 is still Dec 31 2026 in New York.
        val atNewYear = Listings(root, index, Clock.fixed(Instant.parse("2027-01-01T01:00:00Z"), ZoneId.of("America/New_York")))

        assertEquals(listOf(2026), atNewYear.moneyYears())
        assertEquals("Unsold stock on hand: $0.00 at cost", atNewYear.moneyTotals(2026).unsoldStock)
    }
}
