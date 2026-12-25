package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Purchases and the listings made from them: pieces left, and what each purchase has given. */
class PurchaseLinksTest {

    @TempDir
    lateinit var root: File

    private val ids = ArrayDeque(listOf("p1q2", "r3s4"))

    private fun purchases() = Purchases(
        root = root,
        clock = Clock.fixed(Instant.parse("2026-12-21T15:30:00Z"), ZoneId.of("America/New_York")),
        newId = { ids.removeFirst() },
    )

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Alibaba,
        itemCost = "240",
        pieces = "30",
    )

    private val amethyst = PurchaseForm(date = "2025-10-14", supplier = Supplier.Ebay, itemCost = "77.50", pieces = "5")

    @Test
    fun `each listing made from a purchase takes one of its pieces, and Money lists them under it`() {
        purchases().add(quartz)
        purchases().add(amethyst)

        val summaries = purchases().summaries(mapOf("p1q2" to listOf("Quartz pendant", "Quartz necklace")))

        assertEquals("Alibaba · Nov 28 · $8.00 each · 28 left", summaries[0].meta)
        assertEquals(listOf("Quartz pendant", "Quartz necklace"), summaries[0].madeFrom)
        assertEquals("eBay · Oct 14, 2025 · $15.50 each · 5 left", summaries[1].meta)
        assertEquals(emptyList<String>(), summaries[1].madeFrom)
    }

    @Test
    fun `pieces left never goes below none`() {
        purchases().add(quartz.copy(pieces = "1"))

        val meta = purchases().summaries(mapOf("p1q2" to listOf("Quartz pendant", "Quartz necklace"))).single().meta

        assertEquals("Alibaba · Nov 28 · $240.00 each · 0 left", meta)
    }

    @Test
    fun `the listing screen offers each purchase newest first, with supplier, date, pieces left and piece cost`() {
        purchases().add(quartz)
        purchases().add(amethyst)

        assertEquals(
            listOf(
                PurchaseChoice("p1q2", "Quartz points, 30 pcs · Alibaba · Nov 28 (22 left)", "$8.00"),
                PurchaseChoice("r3s4", "5 pcs · eBay · Oct 14, 2025 (5 left)", "$15.50"),
            ),
            purchases().choices(mapOf("p1q2" to List(8) { "Quartz $it" })),
        )
    }

    @Test
    fun `a purchase with no pieces left isn't offered, one with a piece left is`() {
        purchases().add(quartz.copy(pieces = "2"))
        purchases().add(amethyst)

        val offered = purchases().choices(
            mapOf("p1q2" to listOf("Quartz pendant", "Quartz necklace"), "r3s4" to List(4) { "Amethyst $it" }),
        )

        assertEquals(listOf(PurchaseChoice("r3s4", "5 pcs · eBay · Oct 14, 2025 (1 left)", "$15.50")), offered)
    }

    @Test
    fun `the purchase the open listing is linked to is still offered with none left`() {
        purchases().add(quartz.copy(pieces = "2"))
        purchases().add(amethyst.copy(pieces = "1"))
        val madeFrom = mapOf("p1q2" to listOf("Quartz pendant", "Quartz necklace"), "r3s4" to listOf("Amethyst ring"))

        val offered = purchases().choices(madeFrom, linkedTo = "p1q2")

        assertEquals(
            listOf(PurchaseChoice("p1q2", "Quartz points, 2 pcs · Alibaba · Nov 28 (0 left)", "$120.00")),
            offered,
        )
    }

    @Test
    fun `more listings linked than pieces counts as none left`() {
        purchases().add(quartz.copy(pieces = "1"))

        assertEquals(
            emptyList<PurchaseChoice>(),
            purchases().choices(mapOf("p1q2" to listOf("Quartz pendant", "Quartz necklace"))),
        )
    }

    @Test
    fun `a purchase opens by its id, for the piece cost of a listing made from it`() {
        purchases().add(quartz.copy(costPerPiece = "9.25"))

        assertEquals(BigDecimal("9.25"), purchases().get("p1q2")?.costPerPiece)
        assertEquals(null, purchases().get("nope"))
    }
}
