package com.crystallistings.domain

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Integration: purchases kept as folders in a real (temporary) directory. */
class PurchasesTest {

    @TempDir
    lateinit var root: File

    private var now = Instant.parse("2026-12-21T15:30:00Z")
    private val ids = ArrayDeque(listOf("p1q2", "r3s4", "t5u6", "v7w8"))

    private fun purchases(taken: ArrayDeque<String> = ids) = Purchases(
        root = root,
        clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneId.of("America/New_York")
            override fun withZone(zone: ZoneId?): Clock = this
            override fun instant(): Instant = now
        },
        newId = { taken.removeFirst() },
    )

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Alibaba,
        itemCost = "180",
        shipping = "35.50",
        duties = "12.25",
        salesTax = "12.25",
        pieces = "30",
        notes = "Order 1234",
    )

    private fun receipt(bytes: String = "jpeg bytes") = Receipt("jpg") { it.writeText(bytes) }

    private fun files() = root.walk().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.sorted().toList()

    @Test
    fun `a purchase that fails its checks writes nothing`() {
        val result = purchases().add(quartz.copy(pieces = "0"), receipt())

        assertEquals(PurchaseResult.Invalid(PurchaseErrors(pieces = "Enter how many pieces, like 30")), result)
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun `a purchase is its own folder, named by date, name and id, with purchase json and the receipt`() {
        purchases().add(quartz, receipt())

        assertEquals(
            listOf("2026-11-28_quartz-points_p1q2/purchase.json", "2026-11-28_quartz-points_p1q2/receipt.jpg"),
            files(),
        )
        assertEquals("jpeg bytes", File(root, "2026-11-28_quartz-points_p1q2/receipt.jpg").readText())
    }

    @Test
    fun `purchase json holds every field, money as typed`() {
        purchases().add(quartz.copy(costPerPiece = "12.00"), receipt())

        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "id": "p1q2",
                  "name": "Quartz points",
                  "date": "2026-11-28",
                  "supplier": "alibaba",
                  "itemCost": 180,
                  "shipping": 35.50,
                  "duties": 12.25,
                  "salesTax": 12.25,
                  "pieces": 30,
                  "notes": "Order 1234",
                  "costPerPieceOverride": 12.00,
                  "receipt": "receipt.jpg",
                  "createdAt": "2026-12-21T15:30:00Z"
                }
                """,
            ),
            Json.parseToJsonElement(File(root, "2026-11-28_quartz-points_p1q2/purchase.json").readText()),
        )
        // One field a line, as typed, so it reads well from a laptop once it is on the share.
        val lines = File(root, "2026-11-28_quartz-points_p1q2/purchase.json").readLines()
        assertTrue("    \"shipping\": 35.50," in lines, lines.joinToString("\n"))
    }

    @Test
    fun `without a receipt or name, the folder is named by supplier and holds only purchase json`() {
        val saved = purchases().add(quartz.copy(name = "", supplier = Supplier.Ebay)) as PurchaseResult.Saved

        assertEquals(listOf("2026-11-28_ebay_p1q2/purchase.json"), files())
        assertNull(saved.purchase.receipt)
    }

    @Test
    fun `the saved purchase reads back the same, override kept`() {
        val saved = purchases().add(quartz.copy(costPerPiece = "12"), receipt()) as PurchaseResult.Saved

        val read = purchases().all().single()
        assertEquals(saved.purchase, read)
        assertEquals(BigDecimal("12"), read.costPerPiece)
        assertEquals(BigDecimal("8.00"), read.evenSplit)
        assertEquals(LocalDate.of(2026, 11, 28), read.date)
        assertEquals("receipt.jpg", read.receipt)
    }

    @Test
    fun `a receipt that can't be copied leaves no purchase behind`() {
        assertThrows(IOException::class.java) {
            purchases().add(quartz, Receipt("png") { it.writeText("half"); throw IOException("gone") })
        }

        assertEquals(emptyList<String>(), files())
        assertEquals(emptyList<Purchase>(), purchases().all())
    }

    @Test
    fun `purchases come newest first by date bought, then by when she logged them`() {
        val store = purchases()
        store.add(quartz.copy(name = "Older", date = "2026-10-14"))
        store.add(quartz.copy(name = "Same day, first", date = "2026-11-28"))
        now = now.plusSeconds(60)
        store.add(quartz.copy(name = "Same day, second", date = "2026-11-28"))
        store.add(quartz.copy(name = "Last year", date = "2025-12-30"))

        assertEquals(
            listOf("Same day, second", "Same day, first", "Older", "Last year"),
            store.all().map { it.name },
        )
    }

    @Test
    fun `a folder without a readable purchase json, or a hidden one, isn't a purchase`() {
        purchases().add(quartz)
        File(root, "2026-11-01_broken_zzzz").mkdirs()
        File(root, "2026-11-01_broken_zzzz/purchase.json").writeText("{ not json")
        File(root, "2026-11-02_empty_yyyy").mkdirs()
        File(root, ".adding-2026-11-03_half_xxxx").mkdirs()
        File(root, "stray.txt").writeText("not a folder")

        assertEquals(listOf("p1q2"), purchases().all().map { it.id })
    }

    @Test
    fun `no purchases when the folder doesn't exist yet`() {
        assertEquals(emptyList<Purchase>(), Purchases(File(root, "missing"), Clock.systemUTC()).all())
    }

    @Test
    fun `an id already in use is drawn again`() {
        val store = purchases(ArrayDeque(listOf("p1q2", "p1q2", "r3s4")))
        store.add(quartz)
        val second = store.add(quartz) as PurchaseResult.Saved

        assertEquals("r3s4", second.purchase.id)
    }

    @Test
    fun `the Money list shows name and pieces, supplier, date, cost per piece, pieces left and total`() {
        purchases().add(quartz, receipt())
        purchases().add(quartz.copy(name = "", supplier = Supplier.Ebay, date = "2025-10-14", itemCost = "77.5", shipping = "", duties = "", salesTax = "", pieces = "1"))

        assertEquals(
            listOf(
                PurchaseSummary(
                    id = "p1q2",
                    title = "Quartz points, 30 pcs",
                    meta = "Alibaba · Nov 28 · $8.00 each · 30 left",
                    total = "$240.00",
                    notes = "Order 1234",
                    supplier = "Alibaba",
                ),
                PurchaseSummary(
                    id = "r3s4",
                    title = "1 pc",
                    meta = "eBay · Oct 14, 2025 · $77.50 each · 1 left",
                    total = "$77.50",
                    notes = "Order 1234",
                    supplier = "eBay",
                ),
            ),
            purchases().summaries(),
        )
    }

    @Test
    fun `the Money list shows her own cost per piece`() {
        purchases().add(quartz.copy(costPerPiece = "12"))

        assertEquals("Alibaba · Nov 28 · $12.00 each · 30 left", purchases().summaries().single().meta)
    }

    @Test
    fun `the Money list carries each purchase's notes, line breaks kept, and blank notes come through empty`() {
        purchases().add(quartz.copy(notes = "  Order 1234\nTwo were chipped  "))
        purchases().add(quartz.copy(date = "2026-11-01", notes = "   "))

        assertEquals(listOf("Order 1234\nTwo were chipped", ""), purchases().summaries().map { it.notes })
    }
}
