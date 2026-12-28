package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** A purchase's piece cost changed by an edit reaches every listing made from it. */
class PieceCostChangeTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val ids = ArrayDeque(listOf("a1b2", "c3d4", "e5f6", "g7h8"))
    private val pieceCosts = mutableMapOf("p1q2" to BigDecimal("8.00"), "r3s4" to BigDecimal("15.50"))

    private val listings by lazy {
        Listings(
            root = root,
            index = index,
            clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York")),
            newId = { ids.removeFirst() },
            pieceCost = { pieceCosts[it] },
        )
    }

    private fun create(form: ListingForm) = (listings.create(form) as SaveResult.Saved).listing

    private val sale = SaleForm(date = "2026-12-20", price = "30", fees = "3")

    @Test
    fun `a new piece cost goes to every listing made from the purchase, sold ones included, and no other`() {
        val pendant = create(ListingForm("Quartz pendant", purchases = listOf(PickedPurchase("p1q2"))))
        val necklace = create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))
        listings.markSold(necklace.id, sale)
        val amethyst = create(ListingForm("Amethyst ring", purchases = listOf(PickedPurchase("r3s4"))))
        val typed = create(ListingForm("Agate slice", otherCost = "8.00"))

        val changed = listings.changePieceCost("p1q2", BigDecimal("9.25"))

        assertEquals(2, changed)
        assertEquals(BigDecimal("9.25"), listings.get(pendant.id)?.cost)
        assertEquals(BigDecimal("9.25"), listings.get(necklace.id)?.cost)
        assertEquals(BigDecimal("15.50"), listings.get(amethyst.id)?.cost)
        assertEquals(BigDecimal("8.00"), listings.get(typed.id)?.cost)
        assertEquals(
            listOf(BigDecimal("9.25"), BigDecimal("9.25")),
            index.all().filter { it.purchases.any { used -> used.id == "p1q2" } }.map { it.cost },
        )
    }

    @Test
    fun `a sold listing keeps its sale when its cost changes`() {
        val necklace = create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))
        val sold = (listings.markSold(necklace.id, sale) as SaleResult.Saved).listing

        listings.changePieceCost("p1q2", BigDecimal("9.25"))

        assertEquals(sold.copy(purchases = listOf(UsedPurchase("p1q2", 1, BigDecimal("9.25")))), listings.get(necklace.id))
    }

    @Test
    fun `the same piece cost changes no listing`() {
        create(ListingForm("Quartz pendant", purchases = listOf(PickedPurchase("p1q2"))))
        val before = root.walk().first { it.name == LISTING_JSON }.lastModified()

        assertEquals(0, listings.changePieceCost("p1q2", BigDecimal("8.0")))
        assertEquals(before, root.walk().first { it.name == LISTING_JSON }.lastModified())
    }

    @Test
    fun `the profit on Money follows a sold listing's new cost`() {
        val necklace = create(ListingForm("Quartz necklace", purchases = listOf(PickedPurchase("p1q2"))))
        listings.markSold(necklace.id, sale)
        assertEquals("$19.00", listings.moneyTotals(2026).profit)

        listings.changePieceCost("p1q2", BigDecimal("12"))

        assertEquals("$15.00", listings.moneyTotals(2026).profit)
    }
}
