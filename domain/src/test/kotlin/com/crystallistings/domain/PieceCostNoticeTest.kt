package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** What the Edit purchase form says about the listings made from the purchase. */
class PieceCostNoticeTest {

    /** $240 over 30 pieces: $8.00 each. */
    private val saved = Purchase(
        id = "p1q2",
        name = "Quartz points",
        date = LocalDate.parse("2026-11-28"),
        supplier = Supplier.Alibaba,
        itemCost = BigDecimal("200"),
        shipping = BigDecimal("40"),
        duties = BigDecimal.ZERO,
        salesTax = BigDecimal.ZERO,
        pieces = 30,
        notes = "",
        costPerPieceOverride = null,
        receipt = null,
        createdAt = Instant.parse("2026-12-21T15:30:00Z"),
    )

    private val form = PurchaseForm.of(saved)

    /** Shipping up to $70: $9.00 each. */
    private val dearer = form.copy(shipping = "70")

    @Test
    fun `a new piece cost names how many listings it changes`() {
        assertEquals("Saving updates the cost of 3 listings", pieceCostNotice(dearer, saved, listings = 3, sold = 0))
    }

    @Test
    fun `and how many of them sold`() {
        assertEquals("Saving updates the cost of 3 listings, 2 of them sold", pieceCostNotice(dearer, saved, listings = 3, sold = 2))
        assertEquals("Saving updates the cost of 3 listings, 1 of them sold", pieceCostNotice(dearer, saved, listings = 3, sold = 1))
    }

    @Test
    fun `one listing is named in the singular`() {
        assertEquals("Saving updates the cost of 1 listing", pieceCostNotice(dearer, saved, listings = 1, sold = 0))
        assertEquals("Saving updates the cost of 1 listing, which has sold", pieceCostNotice(dearer, saved, listings = 1, sold = 1))
    }

    @Test
    fun `with no listings made from it there is nothing to say`() {
        assertNull(pieceCostNotice(dearer, saved, listings = 0, sold = 0))
    }

    @Test
    fun `nothing is said while the piece cost is what was saved`() {
        assertNull(pieceCostNotice(form, saved, listings = 3, sold = 1))
        // Same amount, written another way.
        assertNull(pieceCostNotice(form.copy(itemCost = "200.00", notes = "Changed"), saved, listings = 3, sold = 1))
    }

    @Test
    fun `her own cost per piece is the piece cost when she types one`() {
        assertEquals("Saving updates the cost of 2 listings", pieceCostNotice(form.copy(costPerPiece = "7"), saved, listings = 2, sold = 0))
        assertNull(pieceCostNotice(form.copy(costPerPiece = "8"), saved, listings = 2, sold = 0))
        // Taking hers away goes back to the even split.
        val hers = saved.copy(costPerPieceOverride = BigDecimal("12"))
        assertEquals("Saving updates the cost of 2 listings", pieceCostNotice(form, hers, listings = 2, sold = 0))
    }

    @Test
    fun `fewer pieces changes the piece cost too`() {
        assertEquals("Saving updates the cost of 2 listings", pieceCostNotice(form.copy(pieces = "20"), saved, listings = 2, sold = 0))
    }

    @Test
    fun `nothing is said while the piece cost can't be worked out`() {
        assertNull(pieceCostNotice(form.copy(pieces = ""), saved, listings = 2, sold = 0))
        assertNull(pieceCostNotice(form.copy(itemCost = "lots"), saved, listings = 2, sold = 0))
        assertNull(pieceCostNotice(form.copy(costPerPiece = "lots"), saved, listings = 2, sold = 0))
    }

    @Test
    fun `the pieces field says how many listings are made from the purchase`() {
        assertNull(madeFromPurchase(0))
        assertEquals("1 listing is made from this purchase", madeFromPurchase(1))
        assertEquals("4 listings are made from this purchase", madeFromPurchase(4))
    }
}
