package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

class PurchaseCostTest {

    private fun purchase(
        itemCost: String = "0",
        shipping: String = "0",
        duties: String = "0",
        salesTax: String = "0",
        pieces: Int = 1,
        override: String? = null,
    ) = Purchase(
        id = "p1q2",
        name = "Quartz points",
        date = LocalDate.of(2026, 11, 28),
        supplier = Supplier.Alibaba,
        itemCost = BigDecimal(itemCost),
        shipping = BigDecimal(shipping),
        duties = BigDecimal(duties),
        salesTax = BigDecimal(salesTax),
        pieces = pieces,
        notes = "",
        costPerPieceOverride = override?.let(::BigDecimal),
        receipt = null,
        createdAt = Instant.parse("2026-12-21T15:00:00Z"),
    )

    @Test
    fun `the total is item cost, shipping, duties and sales tax added up`() {
        assertEquals(BigDecimal("240.00"), purchase("180.00", "35.50", "12.25", "12.25").total)
    }

    @Test
    fun `cost per piece is the total split evenly`() {
        assertEquals(BigDecimal("8.00"), purchase("240", pieces = 30).costPerPiece)
    }

    @Test
    fun `cost per piece is rounded to the cent, half up`() {
        // 10 / 3 = 3.333… and 20 / 3 = 6.666…, 0.25 / 2 = 0.125
        assertEquals(BigDecimal("3.33"), purchase("10", pieces = 3).costPerPiece)
        assertEquals(BigDecimal("6.67"), purchase("20", pieces = 3).costPerPiece)
        assertEquals(BigDecimal("0.13"), purchase("0.25", pieces = 2).costPerPiece)
    }

    @Test
    fun `her own cost per piece wins over the split`() {
        val p = purchase("240", pieces = 30, override = "12.00")

        assertEquals(BigDecimal("12.00"), p.costPerPiece)
        assertEquals(BigDecimal("8.00"), p.evenSplit)
    }
}
