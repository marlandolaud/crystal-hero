package com.crystallistings.smb

import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingIndex
import com.crystallistings.domain.Listings
import com.crystallistings.domain.Platform
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.ShareUnreachable
import com.crystallistings.domain.YearEndReports
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Integration: a year-end report sent to a real Samba server, run in Docker. */
@Testcontainers
class YearEndReportShareTest {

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

    private lateinit var reports: YearEndReports

    private fun settings() = SambaSettings(
        server = "${samba.host}:${samba.getMappedPort(SMB_PORT)}",
        share = "media",
        folder = "Crystals",
        username = "crystal",
        password = "secret",
    )

    /** Each test starts with a fresh Crystals folder on the share, and one sale on the phone. */
    @BeforeEach
    fun freshShareAndSale() {
        samba.execInContainer("sh", "-c", "rm -rf /media/Crystals && mkdir /media/Crystals && chmod 777 /media/Crystals")
        val listings = Listings(File(phone, "Crystals"), MemoryIndex(), clock)
        val id = (listings.create(ListingForm("Quartz point", otherCost = "8")) as SaveResult.Saved).listing.id
        listings.markSold(id, SaleForm("2026-12-01", Platform.Depop, "24"))
        reports = YearEndReports(File(phone, "Reports"), listings, Purchases(File(phone, "Purchases"), clock), clock)
    }

    private fun filesOnServer(): List<String> =
        samba.execInContainer("sh", "-c", "cd /media/Crystals && find . -type f | sort").stdout.lines()
            .filter { it.isNotBlank() }.map { it.removePrefix("./") }

    private fun bytesOnServer(path: String): ByteArray =
        ByteArrayOutputStream().also { share.files(settings()).read(path, it) }.toByteArray()

    @Test
    fun `the CSV and PDF land in Reports under the year, whole`() {
        val made = reports.make(2026)

        reports.send(2026, share.files(settings()))

        assertEquals(listOf("Reports/2026/2026-sales-and-purchases.csv", "Reports/2026/2026-summary.pdf"), filesOnServer())
        assertArrayEquals(made[0].readBytes(), bytesOnServer("Reports/2026/2026-sales-and-purchases.csv"))
        assertArrayEquals(made[1].readBytes(), bytesOnServer("Reports/2026/2026-summary.pdf"))
    }

    @Test
    fun `sending a report made again replaces the one on the share`() {
        reports.make(2026)
        reports.send(2026, share.files(settings()))
        samba.execInContainer("sh", "-c", "echo stale > /media/Crystals/Reports/2026/2026-summary.pdf")

        val made = reports.make(2026)
        reports.send(2026, share.files(settings()))

        assertArrayEquals(made[1].readBytes(), bytesOnServer("Reports/2026/2026-summary.pdf"))
        assertEquals(2, filesOnServer().size)
    }

    @Test
    fun `an unreachable server fails the send, the report kept`() {
        val made = reports.make(2026)
        val unused = ServerSocket(0).use { it.localPort }

        assertThrows<ShareUnreachable> { reports.send(2026, share.files(settings().copy(server = "127.0.0.1:$unused"))) }

        assertTrue(made.all { it.isFile })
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
