package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate

/** What a sale brought in: net payout and profit, as the spec works them out. */
class SaleFiguresTest {

    private val sale = Sale(
        date = LocalDate.parse("2026-12-21"),
        platform = Platform.Depop,
        price = BigDecimal("24.00"),
        shippingCharged = BigDecimal("5.50"),
        fees = BigDecimal("3.10"),
        shippingPaid = BigDecimal("4.20"),
    )

    @Test
    fun `net payout is the price and shipping charged, less fees and shipping paid`() {
        // 24.00 + 5.50 − 3.10 − 4.20
        assertEquals(BigDecimal("22.20"), sale.netPayout)
    }

    @Test
    fun `profit is the net payout less what the piece cost`() {
        assertEquals(BigDecimal("14.20"), sale.profit(cost = BigDecimal("8.00")))
    }

    @Test
    fun `a sale can lose money`() {
        assertEquals(BigDecimal("-2.80"), sale.profit(cost = BigDecimal("25")))
    }

    @Test
    fun `with no cost on the listing there is no profit to show`() {
        assertEquals(null, sale.profit(cost = null))
    }

    @Test
    fun `the form shows net payout and profit while she types`() {
        val form = SaleForm(date = "2026-12-21", price = "24", shippingCharged = "5.50", fees = "3.10", shippingPaid = "")

        assertEquals(SaleFigures(netPayout = "$26.40", profit = "$18.40"), saleFigures(form, cost = BigDecimal("8")))
    }

    @Test
    fun `a loss shows with a minus sign`() {
        val form = SaleForm(price = "5", fees = "1")

        assertEquals("−$4.00", saleFigures(form, cost = BigDecimal("8")).profit)
    }

    @Test
    fun `the figures wait for a sale price`() {
        assertEquals(SaleFigures(null, null), saleFigures(SaleForm(fees = "3"), cost = BigDecimal("8")))
    }

    @Test
    fun `the figures wait while any amount isn't money`() {
        val form = SaleForm(price = "24", shippingCharged = "five")

        assertEquals(SaleFigures(null, null), saleFigures(form, cost = BigDecimal("8")))
    }

    @Test
    fun `with no cost the form shows net payout but no profit`() {
        assertEquals(SaleFigures("$24.00", null), saleFigures(SaleForm(price = "24"), cost = null))
    }

    @Test
    fun `platforms are listed as the screens show them`() {
        assertEquals(
            listOf("Depop", "Facebook Marketplace", "eBay", "Etsy", "Mercari", "Other"),
            Platform.entries.map { it.label },
        )
        assertEquals(Platform.FacebookMarketplace, Platform.fromJson("facebook"))
    }

    @Test
    fun `a sold listing says when and where it sold, and what it made`() {
        assertEquals(
            SoldSummary("Sold Dec 21 on Depop", "Net payout $22.20 · Profit $14.20"),
            soldSummary(sale, cost = BigDecimal("8"), today = LocalDate.parse("2026-12-30")),
        )
    }

    @Test
    fun `a sale from another year gives the year`() {
        assertEquals("Sold Dec 21, 2026 on Depop", soldSummary(sale, cost = null, today = LocalDate.parse("2027-01-02")).sold)
    }

    @Test
    fun `with no cost the summary gives only the net payout`() {
        assertEquals("Net payout $22.20", soldSummary(sale, cost = null, today = LocalDate.parse("2026-12-30")).figures)
    }
}
