package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Money screen's totals for a year, worked out by hand from a seeded set of listings and sales. */
class MoneyTotalsTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.parse("2026-12-22")

    private fun listing(
        id: String,
        cost: String?,
        sale: Sale? = null,
        created: String = "2026-01-05T12:00:00Z",
        fromPurchase: Boolean = true,
    ) = Listing(
        id = id,
        title = "Listing $id",
        description = "",
        price = null,
        createdAt = Instant.parse(created),
        photos = emptyList(),
        status = ListingStatus.Draft,
        purchases = if (fromPurchase) listOf(UsedPurchase("p1", 1, cost?.let(::BigDecimal))) else emptyList(),
        otherCost = if (fromPurchase) null else cost?.let(::BigDecimal),
        sale = sale,
    )

    private fun sale(date: String, platform: Platform, price: String, charged: String = "0", fees: String = "0", paid: String = "0") =
        Sale(LocalDate.parse(date), platform, BigDecimal(price), BigDecimal(charged), BigDecimal(fees), BigDecimal(paid))

    // Hand-worked figures for 2026:
    //   a: Depop Nov 3,   24.00 + 5.50 shipping charged, fees 3.10, shipping paid 4.20, cost 8.00
    //   b: Depop Dec 20,  30.00,                       fees 3.00,                     cost 8.00
    //   c: Facebook Dec 1, 45.00,                                                      cost 15.50
    //   d: eBay 2025-12-30, 50.00 (another year),      fees 6.50,                     cost 10.00
    //   e: unsold, cost 8.00; f: unsold, cost 15.50; g: unsold, no cost
    // Gross sales (price + shipping charged, as on a 1099-K): 29.50 + 30.00 + 45.00 = 104.50
    // Fees + shipping (fees + shipping paid): 7.30 + 3.00 + 0 = 10.30
    // Cost of items sold: 8.00 + 8.00 + 15.50 = 31.50
    // Profit: 104.50 − 10.30 − 31.50 = 62.70
    private val seeded = listOf(
        listing("a", "8.00", sale("2026-11-03", Platform.Depop, "24.00", charged = "5.50", fees = "3.10", paid = "4.20")),
        listing("b", "8.00", sale("2026-12-20", Platform.Depop, "30.00", fees = "3.00")),
        listing("c", "15.50", sale("2026-12-01", Platform.FacebookMarketplace, "45.00")),
        listing("d", "10.00", sale("2025-12-30", Platform.Ebay, "50.00", fees = "6.50"), created = "2025-06-01T12:00:00Z"),
        listing("e", "8.00"),
        listing("f", "15.50"),
        listing("g", null, fromPurchase = false),
    )

    private val totals = moneyTotals(seeded, year = 2026, today = today, zone = zone)

    @Test
    fun `gross sales are the sale prices and shipping charged in that year`() {
        assertEquals("$104.50", totals.grossSales)
    }

    @Test
    fun `fees and shipping are the platform fees and shipping she paid`() {
        assertEquals("$10.30", totals.feesAndShipping)
    }

    @Test
    fun `cost of items sold is the cost of each listing sold that year`() {
        assertEquals("$31.50", totals.costOfItemsSold)
    }

    @Test
    fun `profit is gross sales less fees and shipping and the cost of items sold`() {
        assertEquals("$62.70", totals.profit)
        assertFalse(totals.loss)
    }

    @Test
    fun `this year's profit is the year to date`() {
        assertEquals("Profit, year to date", totals.heading)
    }

    @Test
    fun `an earlier year's profit is named by its year`() {
        assertEquals("Profit, 2025", moneyTotals(seeded, year = 2025, today = today, zone = zone).heading)
    }

    @Test
    fun `gross sales are shown per platform with the number of sales, biggest first`() {
        assertEquals(
            listOf(
                // 59.50 of 104.50 is 56.9%.
                PlatformTotal("Depop", "$59.50", "2 sales", share = 0.569f),
                PlatformTotal("Facebook Marketplace", "$45.00", "1 sale", share = 0.431f),
            ),
            totals.platforms,
        )
    }

    @Test
    fun `platforms with the same gross keep the order of the platform list`() {
        val even = listOf(
            listing("x", "1", sale("2026-02-01", Platform.Etsy, "10")),
            listing("y", "1", sale("2026-02-01", Platform.Depop, "10")),
        )

        assertEquals(listOf("Depop", "Etsy"), moneyTotals(even, 2026, today, zone).platforms.map { it.platform })
    }

    @Test
    fun `the months are broken down in order, with sales, gross and profit`() {
        // Nov: a. Profit 29.50 − 7.30 − 8.00 = 14.20. Dec: b and c. Gross 75.00, profit 75.00 − 3.00 − 23.50 = 48.50.
        assertEquals(
            listOf(
                MonthTotal("November", "1 sale", "$29.50", "$14.20"),
                MonthTotal("December", "2 sales", "$75.00", "$48.50"),
            ),
            totals.months,
        )
    }

    @Test
    fun `unsold stock is the cost of every listing not yet sold`() {
        // e + f; g has no cost.
        assertEquals("Unsold stock on hand: $23.50 at cost", totals.unsoldStock)
    }

    @Test
    fun `another year gives that year's figures`() {
        val last = moneyTotals(seeded, year = 2025, today = today, zone = zone)

        assertEquals("$50.00", last.grossSales)
        assertEquals("$6.50", last.feesAndShipping)
        assertEquals("$10.00", last.costOfItemsSold)
        assertEquals("$33.50", last.profit)
        assertEquals(listOf(PlatformTotal("eBay", "$50.00", "1 sale", share = 1f)), last.platforms)
        assertEquals(listOf(MonthTotal("December", "1 sale", "$50.00", "$33.50")), last.months)
    }

    @Test
    fun `an earlier year's unsold stock is what was listed by its end and not sold by then`() {
        // At the end of 2025 only d had been listed, and it sold Dec 30. A listing made in 2025 that sold in 2026
        // was still stock then.
        val listings = seeded + listing("h", "4.00", sale("2026-01-10", Platform.Depop, "9"), created = "2025-11-01T12:00:00Z")

        assertEquals(
            "Unsold stock at the end of 2025: $4.00 at cost",
            moneyTotals(listings, year = 2025, today = today, zone = zone).unsoldStock,
        )
    }

    @Test
    fun `a listing is counted on the day it was made where she is`() {
        // Made Jan 1 2026 at 03:00 UTC, still Dec 31 2025 in New York: stock at the end of 2025.
        val listings = listOf(listing("n", "6.00", created = "2026-01-01T03:00:00Z"))

        assertEquals(
            "Unsold stock at the end of 2025: $6.00 at cost",
            moneyTotals(listings, year = 2025, today = today, zone = zone).unsoldStock,
        )
    }

    @Test
    fun `a listing made the day after a year ends isn't that year's stock`() {
        val listings = listOf(listing("n", "6.00", created = "2026-01-01T12:00:00Z"))

        assertEquals(
            "Unsold stock at the end of 2025: $0.00 at cost",
            moneyTotals(listings, year = 2025, today = today, zone = zone).unsoldStock,
        )
    }

    @Test
    fun `a sale on the last day of a year is not that year's stock`() {
        val listings = listOf(listing("s", "6.00", sale("2025-12-31", Platform.Depop, "9"), created = "2025-03-01T12:00:00Z"))

        assertEquals(
            "Unsold stock at the end of 2025: $0.00 at cost",
            moneyTotals(listings, year = 2025, today = today, zone = zone).unsoldStock,
        )
    }

    @Test
    fun `a loss shows with a minus sign`() {
        val listings = listOf(listing("l", "20.00", sale("2026-03-01", Platform.Etsy, "12.00", fees = "1.00")))
        val loss = moneyTotals(listings, 2026, today, zone)

        assertEquals("−$9.00", loss.profit)
        assertTrue(loss.loss)
        assertEquals(listOf(MonthTotal("March", "1 sale", "$12.00", "−$9.00")), loss.months)
    }

    @Test
    fun `a year with no sales shows nothing sold`() {
        val none = moneyTotals(seeded, year = 2024, today = today, zone = zone)

        assertEquals("$0.00", none.profit)
        assertFalse(none.loss)
        assertEquals("$0.00", none.grossSales)
        assertEquals(emptyList<PlatformTotal>(), none.platforms)
        assertEquals("No sales in 2024 yet.", none.noSales)
        assertEquals(emptyList<MonthTotal>(), none.months)
        assertNull(none.missingCost)
    }

    @Test
    fun `sales with no cost are counted as costing nothing, and she is told profit is too high`() {
        val listings = seeded + listOf(
            listing("m", null, sale("2026-12-02", Platform.Depop, "10"), fromPurchase = false),
            listing("o", null, sale("2026-12-03", Platform.Depop, "10"), fromPurchase = false),
        )
        val totals = moneyTotals(listings, 2026, today, zone)

        assertEquals("$31.50", totals.costOfItemsSold)
        assertEquals("$82.70", totals.profit)
        assertEquals("2 sales have no cost on the listing, so profit is too high until one is added.", totals.missingCost)
    }

    @Test
    fun `one sale with no cost is told in the singular`() {
        val listings = listOf(listing("m", null, sale("2026-12-02", Platform.Depop, "10"), fromPurchase = false))

        assertEquals(
            "1 sale has no cost on the listing, so profit is too high until one is added.",
            moneyTotals(listings, 2026, today, zone).missingCost,
        )
    }

    @Test
    fun `a year with sales has no word of there being none`() {
        assertNull(totals.noSales)
    }

    @Test
    fun `a year whose sales took in nothing shares nothing out`() {
        val free = listOf(listing("f", "1", sale("2026-02-01", Platform.Other, "0")))

        assertEquals(listOf(PlatformTotal("Other", "$0.00", "1 sale", share = 0f)), moneyTotals(free, 2026, today, zone).platforms)
    }

    @Test
    fun `every sale having a cost says nothing about costs`() {
        assertNull(totals.missingCost)
    }

    @Test
    fun `the years to pick from are those with listings or sales, and this year, newest first`() {
        val listings = seeded + listing("old", "1", created = "2023-05-01T12:00:00Z")

        assertEquals(listOf(2026, 2025, 2023), moneyYears(listings, today, zone))
    }

    @Test
    fun `with nothing yet there is only this year to pick`() {
        assertEquals(listOf(2026), moneyYears(emptyList(), today, zone))
    }

    @Test
    fun `a sale in a year after the listing was made gives that year too`() {
        val listings = listOf(listing("z", "1", sale("2027-01-02", Platform.Depop, "5"), created = "2026-05-01T12:00:00Z"))

        assertEquals(listOf(2027, 2026), moneyYears(listings, today, zone))
    }

    @Test
    fun `a year she only bought stock in is offered too, so its purchases can be reported`() {
        val bought = Purchase(
            id = "p1", name = "", date = LocalDate.parse("2023-05-01"), supplier = Supplier.Ebay,
            itemCost = BigDecimal.TEN, shipping = BigDecimal.ZERO, duties = BigDecimal.ZERO, salesTax = BigDecimal.ZERO,
            pieces = 5, notes = "", costPerPieceOverride = null, receipt = null, createdAt = Instant.parse("2023-05-01T12:00:00Z"),
        )

        assertEquals(listOf(2026, 2025, 2023), moneyYears(seeded, today, zone, purchases = listOf(bought)))
    }
}
