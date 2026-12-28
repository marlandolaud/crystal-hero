package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** The year-end CSV: one row per sale and one per purchase, worked out by hand. */
class YearEndCsvTest {

    private fun listing(
        id: String,
        title: String = "Listing $id",
        cost: String? = "8.00",
        sale: Sale? = null,
    ) = Listing(
        id = id,
        title = title,
        description = "",
        price = null,
        createdAt = Instant.parse("2026-01-05T12:00:00Z"),
        photos = emptyList(),
        status = ListingStatus.Draft,
        otherCost = cost?.let(::BigDecimal),
        sale = sale,
    )

    private fun sale(date: String, platform: Platform, price: String, charged: String = "0", fees: String = "0", paid: String = "0") =
        Sale(LocalDate.parse(date), platform, BigDecimal(price), BigDecimal(charged), BigDecimal(fees), BigDecimal(paid))

    private fun purchase(
        id: String,
        date: String,
        name: String = "Quartz points",
        notes: String = "",
        override: String? = null,
        created: String = "${date}T12:00:00Z",
    ) = Purchase(
        id = id,
        name = name,
        date = LocalDate.parse(date),
        supplier = Supplier.Alibaba,
        itemCost = BigDecimal("200.00"),
        shipping = BigDecimal("30.00"),
        duties = BigDecimal("5.00"),
        salesTax = BigDecimal("5.00"),
        pieces = 30,
        notes = notes,
        costPerPieceOverride = override?.let(::BigDecimal),
        receipt = null,
        createdAt = Instant.parse(created),
    )

    private val header = "Type,Date,Item,Platform or supplier,Sale price,Shipping charged,Gross sales,Platform fees," +
        "Shipping paid,Fees + shipping,Net payout,Cost,Profit,Item cost,Purchase shipping,Duties,Sales tax,Pieces," +
        "Purchase total,Cost per piece,Notes"

    private fun rows(csv: String) = csv.removeSuffix("\r\n").split("\r\n")

    @Test
    fun `the first row names the columns`() {
        assertEquals(header, rows(yearEndCsv(emptyList(), emptyList(), 2026)).single())
    }

    @Test
    fun `a sale's row has its figures, gross sales being price and shipping charged`() {
        // Gross 24.00 + 5.50 = 29.50; fees + shipping 3.10 + 4.20 = 7.30; net 22.20; profit 22.20 − 8.00 = 14.20.
        val sold = listing("a", "Quartz point", sale = sale("2026-11-03", Platform.Depop, "24", "5.5", "3.10", "4.20"))

        assertEquals(
            "Sale,2026-11-03,Quartz point,Depop,24.00,5.50,29.50,3.10,4.20,7.30,22.20,8.00,14.20,,,,,,,,",
            rows(yearEndCsv(listOf(sold), emptyList(), 2026))[1],
        )
    }

    @Test
    fun `a sale with no cost counts it as nothing, as Money does, and says so`() {
        val sold = listing("a", "Geode", cost = null, sale = sale("2026-12-01", Platform.FacebookMarketplace, "45"))

        assertEquals(
            "Sale,2026-12-01,Geode,Facebook Marketplace,45.00,0.00,45.00,0.00,0.00,0.00,45.00,,45.00,,,,,,,," +
                "No cost on the listing; counted as 0.00",
            rows(yearEndCsv(listOf(sold), emptyList(), 2026))[1],
        )
    }

    @Test
    fun `a sale at a loss shows a minus sign`() {
        val sold = listing("a", "Agate", cost = "20", sale = sale("2026-12-01", Platform.Ebay, "15", fees = "2"))

        assertEquals("-7.00", rows(yearEndCsv(listOf(sold), emptyList(), 2026))[1].split(",")[12])
    }

    @Test
    fun `a purchase's row has its costs, pieces, total and cost per piece`() {
        val lot = purchase("p1", "2026-11-28", notes = "Two cracked")

        assertEquals(
            "Purchase,2026-11-28,Quartz points,Alibaba,,,,,,,,,,200.00,30.00,5.00,5.00,30,240.00,8.00,Two cracked",
            rows(yearEndCsv(emptyList(), listOf(lot), 2026))[1],
        )
    }

    @Test
    fun `a purchase's cost per piece is her own figure when she set one`() {
        val lot = purchase("p1", "2026-11-28", override = "9.50")

        assertEquals("9.50", rows(yearEndCsv(emptyList(), listOf(lot), 2026))[1].split(",")[19])
    }

    @Test
    fun `only sales and purchases dated in the year are listed, unsold listings never`() {
        val csv = yearEndCsv(
            listOf(
                listing("a", "This year", sale = sale("2026-01-01", Platform.Depop, "10")),
                listing("b", "Last year", sale = sale("2025-12-31", Platform.Depop, "10")),
                listing("c", "Next year", sale = sale("2027-01-01", Platform.Depop, "10")),
                listing("d", "Unsold"),
            ),
            listOf(purchase("p1", "2026-12-31", name = "Bought this year"), purchase("p2", "2025-12-31", name = "Bought last year")),
            2026,
        )

        assertEquals(listOf("This year", "Bought this year"), rows(csv).drop(1).map { it.split(",")[2] })
    }

    @Test
    fun `sales come first, by date, then purchases by date and when she logged them`() {
        val csv = yearEndCsv(
            listOf(
                listing("a", "December", sale = sale("2026-12-01", Platform.Depop, "10")),
                listing("b", "March", sale = sale("2026-03-01", Platform.Depop, "10")),
            ),
            listOf(
                purchase("p1", "2026-06-01", name = "June second", created = "2026-06-01T15:00:00Z"),
                purchase("p2", "2026-02-01", name = "February"),
                purchase("p3", "2026-06-01", name = "June first", created = "2026-06-01T09:00:00Z"),
            ),
            2026,
        )

        assertEquals(
            listOf("March", "December", "February", "June first", "June second"),
            rows(csv).drop(1).map { it.split(",")[2] },
        )
    }

    @Test
    fun `a field with a comma, quote or line break is quoted, its quotes doubled`() {
        val lot = purchase("p1", "2026-11-28", name = "Rose \"AAA\" quartz", notes = "Two cracked,\none chipped")

        assertEquals(
            "Purchase,2026-11-28,\"Rose \"\"AAA\"\" quartz\",Alibaba,,,,,,,,,,200.00,30.00,5.00,5.00,30,240.00,8.00," +
                "\"Two cracked,\none chipped\"",
            rows(yearEndCsv(emptyList(), listOf(lot), 2026))[1],
        )
    }

    @Test
    fun `text a spreadsheet would run as a formula is kept as text`() {
        val csv = yearEndCsv(
            listOf(listing("a", "=SUM(A1)", sale = sale("2026-01-01", Platform.Depop, "10"))),
            listOf(
                purchase("p1", "2026-02-01", name = "+1 lot", notes = "-cracked"),
                purchase("p2", "2026-03-01", name = "@home", notes = "\tTab"),
            ),
            2026,
        )

        val cells = rows(csv).drop(1).map { it.split(",") }
        assertEquals(listOf("'=SUM(A1)", "'+1 lot", "'@home"), cells.map { it[2] })
        assertEquals(listOf("'-cracked", "'\tTab"), cells.drop(1).map { it[20] })
    }

    @Test
    fun `rows end with a carriage return and line feed, as CSV has them`() {
        assertEquals("$header\r\n", yearEndCsv(emptyList(), emptyList(), 2026))
    }

    @Test
    fun `the sales rows add up to the Money screen's totals for the year`() {
        val listings = listOf(
            listing("a", cost = "8.00", sale = sale("2026-11-03", Platform.Depop, "24.00", "5.50", "3.10", "4.20")),
            listing("b", cost = "8.00", sale = sale("2026-12-20", Platform.Depop, "30.00", fees = "3.00")),
            listing("c", cost = null, sale = sale("2026-12-01", Platform.FacebookMarketplace, "45.00")),
            listing("d", cost = "10.00", sale = sale("2025-12-30", Platform.Ebay, "50.00", fees = "6.50")),
        )
        val sales = rows(yearEndCsv(listings, emptyList(), 2026)).drop(1).map { it.split(",") }
        fun sum(column: Int) = "$" + sales.map { BigDecimal(it[column].ifEmpty { "0" }) }.fold(BigDecimal.ZERO, BigDecimal::add)
        val money = moneyTotals(listings, 2026, LocalDate.parse("2026-12-22"), java.time.ZoneOffset.UTC)

        assertEquals(money.grossSales, sum(6))
        assertEquals(money.feesAndShipping, sum(9))
        assertEquals(money.costOfItemsSold, sum(11))
        assertEquals(money.profit, sum(12))
    }
}
