package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.FileNotFoundException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Each bulk purchase is kept on the share too, as its folder under Purchases/. */
class PurchaseSendTest {

    @TempDir
    lateinit var root: File

    private val remote = InMemoryRemoteFiles()
    private val ids = ArrayDeque(listOf("p1q2", "r3s4"))
    private val purchases by lazy {
        Purchases(
            root = root,
            clock = Clock.fixed(Instant.parse("2026-12-21T15:30:00Z"), ZoneId.of("America/New_York")),
            newId = { ids.removeFirst() },
        )
    }

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Alibaba,
        itemCost = "180",
        shipping = "35.50",
        pieces = "30",
        costPerPiece = "9.00",
    )

    private val folder = "Purchases/2026-11-28_quartz-points_p1q2"

    private fun add(form: PurchaseForm = quartz, receipt: String? = "receipt bytes"): Purchase {
        val result = purchases.add(form, receipt?.let { bytes -> Receipt("jpg") { it.writeText(bytes) } })
        return (result as PurchaseResult.Saved).purchase
    }

    @Test
    fun `a purchase goes to the share as its folder under Purchases, with purchase json and the receipt`() {
        add()

        purchases.send("p1q2", remote)

        assertEquals(setOf("$folder/purchase.json", "$folder/receipt.jpg"), remote.files.keys)
        assertEquals("receipt bytes", remote.text("$folder/receipt.jpg"))
        assertEquals(purchases.get("p1q2"), PurchaseJson.decode(remote.text("$folder/purchase.json")))
    }

    @Test
    fun `purchase json goes last, so a folder without one never finished sending`() {
        add()

        purchases.send("p1q2", remote)

        val writes = remote.calls.filter { it.startsWith("write ") }
        assertEquals(listOf("write $folder/receipt.jpg.part", "write $folder/purchase.json.part"), writes)
    }

    @Test
    fun `a purchase without a receipt sends only purchase json`() {
        add(receipt = null)

        purchases.send("p1q2", remote)

        assertEquals(setOf("$folder/purchase.json"), remote.files.keys)
    }

    @Test
    fun `a receipt already whole on the share isn't sent again, but purchase json always is`() {
        add()
        purchases.send("p1q2", remote)
        remote.calls.clear()

        purchases.send("p1q2", remote)

        val writes = remote.calls.filter { it.startsWith("write ") }
        assertEquals(listOf("write $folder/purchase.json.part"), writes)
    }

    @Test
    fun `a receipt that lands short stops the send before purchase json`() {
        add()
        remote.shortWrites += "$folder/receipt.jpg.part"

        assertThrows<UploadCheckFailed> { purchases.send("p1q2", remote) }

        assertEquals(emptySet<String>(), remote.files.keys)
    }

    @Test
    fun `a purchase that isn't on the phone can't be sent`() {
        add()

        val error = assertThrows<FileNotFoundException> { purchases.send("zz99", remote) }

        assertEquals("No purchase zz99 on the phone", error.message)
        assertEquals(emptyList<String>(), remote.calls)
    }
}
