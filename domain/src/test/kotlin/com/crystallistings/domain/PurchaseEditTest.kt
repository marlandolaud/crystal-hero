package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Integration: editing a purchase kept as a folder in a real (temporary) directory. */
class PurchaseEditTest {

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
        supplier = Supplier.Ebay,
        itemCost = "180",
        shipping = "35.50",
        duties = "12.25",
        salesTax = "12.25",
        pieces = "30",
        notes = "Order 1234",
        costPerPiece = "9.50",
    )

    private fun saved(form: PurchaseForm = quartz, receipt: Receipt? = null) =
        (purchases().add(form, receipt) as PurchaseResult.Saved).purchase

    @Test
    fun `a form built from a saved purchase holds every field, her own cost per piece included`() {
        assertEquals(quartz, PurchaseForm.of(saved()))
    }

    @Test
    fun `a form built from a purchase without her own cost per piece leaves it blank`() {
        val form = quartz.copy(costPerPiece = "", shipping = "0")

        assertEquals(form, PurchaseForm.of(saved(form)))
    }

    private fun files() = root.walk().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.sorted().toList()

    @Test
    fun `an edit rewrites purchase json in the folder it was first saved in, keeping its id and when she logged it`() {
        val before = saved()

        val result = purchases().update("p1q2", quartz.copy(name = "Rose quartz", date = "2026-12-01", shipping = "40"))

        val after = (result as PurchaseResult.Saved).purchase
        assertEquals(
            before.copy(name = "Rose quartz", date = LocalDate.parse("2026-12-01"), shipping = BigDecimal("40")),
            after,
        )
        assertEquals(listOf("2026-11-28_quartz-points_p1q2/purchase.json"), files())
        assertEquals(after, purchases().get("p1q2"))
    }

    @Test
    fun `an edit that fails the form's checks changes nothing`() {
        val before = saved()

        val result = purchases().update("p1q2", quartz.copy(itemCost = ""))

        assertEquals(PurchaseResult.Invalid(PurchaseErrors(itemCost = "Enter what the pieces cost, like 180 or 180.50")), result)
        assertEquals(before, purchases().get("p1q2"))
    }

    @Test
    fun `fewer pieces than the listings made from it is refused, saying how many there are`() {
        val before = saved()

        val result = purchases().update("p1q2", quartz.copy(pieces = "2"), madeFrom = List(3) { MadeFrom("Quartz $it") })

        assertEquals(
            PurchaseResult.Invalid(PurchaseErrors(pieces = "3 listings are made from this purchase, so it needs at least 3 pieces")),
            result,
        )
        assertEquals(before, purchases().get("p1q2"))
    }

    @Test
    fun `as many pieces as the listings made from it is fine`() {
        saved()

        val result = purchases().update("p1q2", quartz.copy(pieces = "3"), madeFrom = List(3) { MadeFrom("Quartz $it") })

        assertEquals(3, (result as PurchaseResult.Saved).purchase.pieces)
    }

    private fun receipt(extension: String, bytes: String) = Receipt(extension) { it.writeText(bytes) }

    @Test
    fun `an edit keeps the receipt unless she changes it`() {
        saved(receipt = receipt("jpg", "old"))

        val after = (purchases().update("p1q2", quartz.copy(notes = "")) as PurchaseResult.Saved).purchase

        assertEquals("receipt.jpg", after.receipt)
        assertEquals("old", File(root, "2026-11-28_quartz-points_p1q2/receipt.jpg").readText())
    }

    @Test
    fun `a new receipt of the same type takes the old one's place`() {
        saved(receipt = receipt("jpg", "old"))

        val result = purchases().update("p1q2", quartz, ReceiptChange.Replace(receipt("jpg", "new")))

        assertEquals("receipt.jpg", (result as PurchaseResult.Saved).purchase.receipt)
        assertEquals("new", File(root, "2026-11-28_quartz-points_p1q2/receipt.jpg").readText())
    }

    @Test
    fun `a new receipt of another type is kept and the old one deleted`() {
        saved(receipt = receipt("jpg", "old"))

        val result = purchases().update("p1q2", quartz, ReceiptChange.Replace(receipt("png", "new")))

        assertEquals("receipt.png", (result as PurchaseResult.Saved).purchase.receipt)
        assertEquals(
            listOf("2026-11-28_quartz-points_p1q2/purchase.json", "2026-11-28_quartz-points_p1q2/receipt.png"),
            files().filterNot { it.substringAfterLast('/').startsWith(".") },
        )
        assertEquals("new", File(root, "2026-11-28_quartz-points_p1q2/receipt.png").readText())
    }

    @Test
    fun `a receipt can be added to a purchase saved without one`() {
        saved()

        val result = purchases().update("p1q2", quartz, ReceiptChange.Replace(receipt("jpg", "new")))

        assertEquals("receipt.jpg", (result as PurchaseResult.Saved).purchase.receipt)
        assertEquals("new", File(root, "2026-11-28_quartz-points_p1q2/receipt.jpg").readText())
    }

    @Test
    fun `a removed receipt is deleted from the folder`() {
        saved(receipt = receipt("jpg", "old"))

        val result = purchases().update("p1q2", quartz, ReceiptChange.Remove)

        assertEquals(null, (result as PurchaseResult.Saved).purchase.receipt)
        assertEquals(listOf("2026-11-28_quartz-points_p1q2/purchase.json"), files())
    }

    @Test
    fun `a new receipt that can't be copied leaves the purchase and its receipt as they were`() {
        val before = saved(receipt = receipt("jpg", "old"))

        assertThrows(IOException::class.java) {
            purchases().update(
                "p1q2",
                quartz.copy(notes = "changed"),
                ReceiptChange.Replace(Receipt("png") { throw IOException("Couldn't read it") }),
            )
        }

        assertEquals(before, purchases().get("p1q2"))
        assertEquals(
            listOf("2026-11-28_quartz-points_p1q2/purchase.json", "2026-11-28_quartz-points_p1q2/receipt.jpg"),
            files(),
        )
    }

    @Test
    fun `a refused edit doesn't write the new receipt`() {
        saved(receipt = receipt("jpg", "old"))

        purchases().update("p1q2", quartz.copy(pieces = ""), ReceiptChange.Replace(receipt("jpg", "new")))

        assertEquals("old", File(root, "2026-11-28_quartz-points_p1q2/receipt.jpg").readText())
    }
}
