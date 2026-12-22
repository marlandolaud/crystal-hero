package com.crystallistings.smb

import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingIndex
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.Listings
import com.crystallistings.domain.RemoteFiles
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.RebuildResult
import com.crystallistings.domain.ShareDownload
import com.crystallistings.domain.ShareRebuild
import com.crystallistings.domain.ShareRefused
import com.crystallistings.domain.ShareUnreachable
import com.crystallistings.domain.ShareUpload
import com.crystallistings.domain.UploadCheckFailed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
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
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Integration: Send to share against a real Samba server, run in Docker. */
@Testcontainers
class SendToShareTest {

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

    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))
    private val folder = "/media/Crystals/2026/2026-12-20_quartz-necklace_a1b2"

    private lateinit var listings: Listings

    private fun settings() = SambaSettings(
        server = "${samba.host}:${samba.getMappedPort(SMB_PORT)}",
        share = "media",
        folder = "Crystals",
        username = "crystal",
        password = "secret",
    )

    private val share = JcifsShare()

    /** Each test starts with a fresh Crystals folder on the share and a two-photo listing on the phone. */
    @BeforeEach
    fun freshShareAndListing() {
        samba.execInContainer("sh", "-c", "rm -rf /media/Crystals && mkdir /media/Crystals && chmod 777 /media/Crystals")
        listings = Listings(File(phone, "Crystals"), MemoryIndex(), clock, newId = { "a1b2" })
        listings.create(ListingForm("Quartz necklace", "Clear quartz"))
        shoot("first photo, the cover")
        shoot("second photo")
    }

    private fun shoot(bytes: String) {
        val capture = listings.newCapture("a1b2")
        capture.writeText(bytes)
        listings.addPhoto("a1b2", capture)
    }

    /** The files under [path] on the server, relative to it, sorted. */
    private fun filesOnServer(path: String = "/media/Crystals"): List<String> =
        samba.execInContainer("sh", "-c", "cd $path && find . -type f | sort").stdout.lines()
            .filter { it.isNotBlank() }.map { it.removePrefix("./") }

    private fun readOnServer(path: String) = samba.execInContainer("cat", path).stdout

    private fun send(remote: RemoteFiles = share.files(settings())) = ShareUpload(listings, clock).send("a1b2", remote)

    @Test
    fun `a listing lands as one folder under its year, every file whole, listing json beside them`() {
        val sent = send()

        assertEquals(
            listOf(
                "2026/2026-12-20_quartz-necklace_a1b2/01.jpg",
                "2026/2026-12-20_quartz-necklace_a1b2/02.jpg",
                "2026/2026-12-20_quartz-necklace_a1b2/listing.json",
            ),
            filesOnServer(),
        )
        assertEquals("first photo, the cover", readOnServer("$folder/01.jpg"))
        assertEquals("second photo", readOnServer("$folder/02.jpg"))
        val json = readOnServer("$folder/listing.json")
        assert("\"status\": \"uploaded\"" in json) { json }
        assert("\"uploadedAt\": \"2026-12-20T15:30:00Z\"" in json) { json }
        assertEquals(ListingStatus.Uploaded, sent.status)
    }

    @Test
    fun `a file that lands short fails the size check and leaves no listing json`() {
        // The server keeps one byte too few of 02.jpg, as a dropped connection might.
        val truncating = object : RemoteFiles by share.files(settings()) {
            override fun write(path: String, from: InputStream) {
                share.files(settings()).write(path, from)
                if (path.endsWith("02.jpg.part")) {
                    samba.execInContainer("truncate", "-s", "${"second photo".length - 1}", "/media/Crystals/$path")
                }
            }
        }

        assertThrows<UploadCheckFailed> { send(truncating) }

        assertEquals(listOf("01.jpg"), filesOnServer(folder))
        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
    }

    @Test
    fun `an upload cut off midway is finished by the next try, with no part files or duplicates`() {
        val real = share.files(settings())
        val cutOff = object : RemoteFiles by real {
            override fun write(path: String, from: InputStream) {
                if (path.endsWith("02.jpg.part")) real.write(path, BreaksAfter(4, from)) else real.write(path, from)
            }
        }
        assertThrows<IOException> { send(cutOff) }
        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
        assert("listing.json" !in filesOnServer(folder))

        send()

        assertEquals(listOf("01.jpg", "02.jpg", "listing.json"), filesOnServer(folder))
        assertEquals("second photo", readOnServer("$folder/02.jpg"))
        assertEquals(ListingStatus.Uploaded, listings.get("a1b2")!!.status)
    }

    @Test
    fun `a server that can't be reached is reported as unreachable`() {
        val unused = ServerSocket(0).use { it.localPort }

        assertThrows<ShareUnreachable> { send(share.files(settings().copy(server = "127.0.0.1:$unused"))) }

        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
    }

    @Test
    fun `a wrong password is reported as the login being refused`() {
        val refused = assertThrows<ShareRefused> { send(share.files(settings().copy(password = "wrong"))) }

        assertEquals("Wrong username or password", refused.reason)
        assertEquals(ListingStatus.Draft, listings.get("a1b2")!!.status)
    }

    @Test
    fun `a file that isn't there has no size`() {
        assertNull(share.files(settings()).size("2026/nothing.jpg"))
    }

    @Test
    fun `renaming over a file replaces it`() {
        val files = share.files(settings())
        files.makeFolders("2026")
        files.write("2026/a.txt", "new".byteInputStream())
        files.write("2026/b.txt", "old".byteInputStream())

        files.rename("2026/a.txt", "2026/b.txt")

        assertEquals(listOf("b.txt"), filesOnServer("/media/Crystals/2026"))
        assertEquals("new", readOnServer("/media/Crystals/2026/b.txt"))
    }

    @Test
    fun `deleting a file that isn't there is fine, and making a folder that is there too`() {
        val files = share.files(settings())
        files.makeFolders("2026/x")
        files.makeFolders("2026/x")

        files.delete("2026/x/nothing.jpg")

        assertEquals("", samba.execInContainer("ls", "/media/Crystals/2026/x").stdout)
    }

    /** Reads [limit] bytes of [from], then fails as a dropped connection does. */
    private class BreaksAfter(private val limit: Int, from: InputStream) : FilterInputStream(from) {
        private var read = 0

        override fun read(): Int = if (read++ >= limit) throw IOException("Connection reset") else super.read()

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (read >= limit) throw IOException("Connection reset")
            val n = super.read(b, off, minOf(len, limit - read))
            if (n > 0) read += n
            return n
        }
    }

    /** Sends the listing, then removes its full-size files from the phone, as once it has been posted. */
    private fun sendAndRemove() {
        send()
        listings.removeFromPhone("a1b2") { _, into -> into.writeText("thumb") }
    }

    @Test
    fun `a listing removed from the phone comes back whole from the share`() {
        sendAndRemove()

        ShareDownload(listings).download("a1b2", share.files(settings()))

        val files = listings.photoFiles("a1b2")
        assertEquals(listOf("first photo, the cover", "second photo"), files.map { it.readText() })
    }

    @Test
    fun `downloading from a server that can't be reached is reported as unreachable`() {
        sendAndRemove()
        val unused = ServerSocket(0).use { it.localPort }

        assertThrows<ShareUnreachable> {
            ShareDownload(listings).download("a1b2", share.files(settings().copy(server = "127.0.0.1:$unused")))
        }

        assertEquals(listOf("01.jpg", "02.jpg"), listings.missingFromPhone("a1b2"))
    }

    @Test
    fun `the folders in a folder are listed, without its files, and none for a folder that isn't there`() {
        val files = share.files(settings())
        files.makeFolders("2026/2026-12-20_quartz-necklace_a1b2")
        files.makeFolders("2025/2025-11-02_rose-quartz_r0s3")
        files.write("notes.txt", "not a folder".byteInputStream())

        assertEquals(listOf("2025", "2026"), files.folders("").sorted())
        assertEquals(listOf("2026-12-20_quartz-necklace_a1b2"), files.folders("2026"))
        assertEquals(emptyList<String>(), files.folders("1999"))
    }

    @Test
    fun `a new phone gets the listing back from the share, with thumbnails and no full-size files`() {
        send()
        val newPhone = Listings(File(phone, "new-phone"), MemoryIndex(), clock)

        val result = ShareRebuild(newPhone).rebuild(
            share.files(settings()),
            thumbnail = { source, into -> into.writeText("thumb of ${source.readText()}") },
        )

        assertEquals(RebuildResult(added = 1, incomplete = 0), result)
        assertEquals(ListingStatus.Uploaded, newPhone.get("a1b2")!!.status)
        assertEquals(listOf("01.jpg", "02.jpg"), newPhone.missingFromPhone("a1b2"))
        assertEquals(
            listOf("thumb of first photo, the cover", "thumb of second photo"),
            newPhone.previewFiles("a1b2").map { it.readText() },
        )
    }

    private class MemoryIndex : ListingIndex {
        private val byId = linkedMapOf<String, Listing>()
        override fun put(listing: Listing) {
            byId[listing.id] = listing
        }
        override fun all(): List<Listing> = byId.values.toList()
        override fun search(text: String): List<Listing> = all() // Sending never searches.
        override fun replaceAll(listings: List<Listing>) {
            byId.clear()
            listings.forEach(::put)
        }
        override fun remove(id: String) {
            byId.remove(id)
        }
    }
}
