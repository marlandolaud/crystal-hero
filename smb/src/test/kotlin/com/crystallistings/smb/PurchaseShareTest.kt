package com.crystallistings.smb

import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingIndex
import com.crystallistings.domain.Listings
import com.crystallistings.domain.MadeFrom
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import com.crystallistings.domain.ReceiptChange
import com.crystallistings.domain.RebuildResult
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.ShareRebuild
import com.crystallistings.domain.ShareUnreachable
import com.crystallistings.domain.ShareUpload
import com.crystallistings.domain.Supplier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName
import java.io.File
import java.math.BigDecimal
import java.net.ServerSocket
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Integration: bulk purchases kept on a real Samba server, run in Docker, and brought back to a new phone. */
@Testcontainers
class PurchaseShareTest {

    companion object {
        private const val SMB_PORT = 445

        /** One share, "media", that only "crystal" (password "secret") can use. */
        @Container
        @JvmStatic
        val samba: GenericContainer<*> = GenericContainer(DockerImageName.parse("dperson/samba:latest"))
            .withCommand("-u", "crystal;secret", "-s", "media;/media;yes;no;no;crystal", "-p")
            .withExposedPorts(SMB_PORT)
            .waitingFor(Wait.forListeningPort())
    }

    @TempDir
    lateinit var phone: File

    private val clock = Clock.fixed(Instant.parse("2026-12-22T15:00:00Z"), ZoneId.of("America/New_York"))
    private val share = JcifsShare()
    private val ids = ArrayDeque(listOf("p1q2"))
    private val purchases by lazy { Purchases(File(phone, "Purchases"), clock, newId = { ids.removeFirst() }) }

    private fun settings() = SambaSettings(
        server = "${samba.host}:${samba.getMappedPort(SMB_PORT)}",
        share = "media",
        folder = "Crystals",
        username = "crystal",
        password = "secret",
    )

    @BeforeEach
    fun freshShare() {
        samba.execInContainer("sh", "-c", "rm -rf /media/Crystals && mkdir /media/Crystals && chmod 777 /media/Crystals")
    }

    private fun filesOnServer(): List<String> =
        samba.execInContainer("sh", "-c", "cd /media/Crystals && find . -type f | sort").stdout.lines()
            .filter { it.isNotBlank() }.map { it.removePrefix("./") }

    private fun quartz() = (
        purchases.add(
            PurchaseForm(
                name = "Quartz points",
                date = "2026-11-28",
                supplier = Supplier.Ebay,
                itemCost = "180",
                pieces = "30",
                costPerPiece = "9.00",
            ),
            Receipt("png") { it.writeText("receipt bytes") },
        ) as PurchaseResult.Saved
        ).purchase

    @Test
    fun `a purchase lands in Purchases as its folder, with purchase json and the receipt`() {
        quartz()

        purchases.send("p1q2", share.files(settings()))

        assertEquals(
            listOf(
                "Purchases/2026-11-28_quartz-points_p1q2/purchase.json",
                "Purchases/2026-11-28_quartz-points_p1q2/receipt.png",
            ),
            filesOnServer(),
        )
        val receipt = samba.execInContainer("cat", "/media/Crystals/Purchases/2026-11-28_quartz-points_p1q2/receipt.png")
        assertEquals("receipt bytes", receipt.stdout)
    }

    @Test
    fun `a new phone gets the purchase back, override and receipt kept, with the listing made from it linked`() {
        val quartz = quartz()
        val listings = Listings(File(phone, "Crystals"), MemoryIndex(), clock, pieceCost = { purchases.get(it)?.costPerPiece })
        val made = (listings.create(ListingForm("Quartz point", purchases = listOf(PickedPurchase("p1q2")))) as SaveResult.Saved).listing
        purchases.send("p1q2", share.files(settings()))
        ShareUpload(listings, clock).send(made.id, share.files(settings()))
        val newPurchases = Purchases(File(phone, "new-phone/Purchases"), clock)
        val newListings = Listings(File(phone, "new-phone/Crystals"), MemoryIndex(), clock)

        val result = ShareRebuild(newListings, newPurchases).rebuild(share.files(settings()), thumbnail = { _, _ -> })

        assertEquals(RebuildResult(added = 1, incomplete = 0, purchases = 1), result)
        assertEquals(quartz, newPurchases.get("p1q2"))
        assertEquals(BigDecimal("9.00"), newPurchases.get("p1q2")!!.costPerPiece)
        assertEquals("receipt bytes", newPurchases.receiptFile(quartz)!!.readText())
        assertEquals(listOf("Quartz point"), newPurchases.summaries(newListings.madeFrom()).single().madeFrom)
    }

    @Test
    fun `listings saved before and since a listing could use several purchases both come back linked`() {
        quartz()
        purchases.send("p1q2", share.files(settings()))
        fun onShare(folder: String, json: String) = share.files(settings()).run {
            makeFolders("2026/$folder")
            write("2026/$folder/listing.json", json.byteInputStream())
        }
        onShare(
            "2026-12-01_ring_a1b2",
            """{"id": "a1b2", "title": "Ring", "description": "", "price": null, "createdAt": "2026-12-01T17:00:00Z",
                "photos": [], "status": "uploaded", "purchase": "p1q2", "cost": 9.00}""",
        )
        onShare(
            "2026-12-02_bracelet_c3d4",
            """{"id": "c3d4", "title": "Bracelet", "description": "", "price": null, "createdAt": "2026-12-02T17:00:00Z",
                "photos": [], "status": "uploaded", "otherCost": 1.00, "cost": 21.00, "purchases": [
                {"id": "p1q2", "quantity": 2, "pieceCost": 9.00}, {"id": "x9y8", "quantity": 1, "pieceCost": 2.00}]}""",
        )
        val newPurchases = Purchases(File(phone, "new-phone/Purchases"), clock)
        val newListings = Listings(File(phone, "new-phone/Crystals"), MemoryIndex(), clock)

        ShareRebuild(newListings, newPurchases).rebuild(share.files(settings()), thumbnail = { _, _ -> })

        assertEquals(
            mapOf("p1q2" to listOf(MadeFrom("Bracelet", 2), MadeFrom("Ring")), "x9y8" to listOf(MadeFrom("Bracelet"))),
            newListings.madeFrom(),
        )
        assertEquals(BigDecimal("9.00") to BigDecimal("21.00"), newListings.get("a1b2")?.cost to newListings.get("c3d4")?.cost)
    }

    @Test
    fun `an edited purchase and its replaced receipt land in the folder it was first sent to`() {
        quartz()
        purchases.send("p1q2", share.files(settings()))

        val edited = purchases.update(
            "p1q2",
            PurchaseForm(name = "Rose quartz", date = "2026-12-01", supplier = Supplier.Ebay, itemCost = "200", pieces = "30"),
            // The same name and size as the receipt already there.
            ReceiptChange.Replace(Receipt("png") { it.writeText("RECEIPT BYTES") }),
        ) as PurchaseResult.Saved
        purchases.send("p1q2", share.files(settings()))

        assertEquals(
            listOf(
                "Purchases/2026-11-28_quartz-points_p1q2/purchase.json",
                "Purchases/2026-11-28_quartz-points_p1q2/receipt.png",
            ),
            filesOnServer(),
        )
        val folder = "/media/Crystals/Purchases/2026-11-28_quartz-points_p1q2"
        assertEquals("RECEIPT BYTES", samba.execInContainer("cat", "$folder/receipt.png").stdout)
        val json = samba.execInContainer("cat", "$folder/purchase.json").stdout
        val newPhone = Purchases(File(phone, "new-phone/Purchases"), clock)
        ShareRebuild(Listings(File(phone, "new-phone/Crystals"), MemoryIndex(), clock), newPhone)
            .rebuild(share.files(settings()), thumbnail = { _, _ -> })
        assertEquals(edited.purchase, newPhone.get("p1q2"))
        assertEquals(true, "Rose quartz" in json)
    }

    @Test
    fun `an unreachable server fails the send, the purchase kept on the phone`() {
        quartz()
        val unused = ServerSocket(0).use { it.localPort }

        assertThrows<ShareUnreachable> { purchases.send("p1q2", share.files(settings().copy(server = "127.0.0.1:$unused"))) }

        assertEquals(1, purchases.all().size)
    }

    private class MemoryIndex : ListingIndex {
        private val byId = linkedMapOf<String, Listing>()
        override fun put(listing: Listing) {
            byId[listing.id] = listing
        }
        override fun all(): List<Listing> = byId.values.toList()
        override fun search(text: String): List<Listing> = all()
        override fun replaceAll(listings: List<Listing>) {
            byId.clear()
            listings.forEach(::put)
        }
        override fun remove(id: String) {
            byId.remove(id)
        }
    }
}
