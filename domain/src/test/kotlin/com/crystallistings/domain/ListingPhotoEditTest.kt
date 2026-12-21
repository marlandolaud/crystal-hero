package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Saving an edited photo over the original in its listing, and the editor's "Photo N of M". */
class ListingPhotoEditTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneId.of("America/New_York"))

    private fun listings() = Listings(root, index, clock, newId = { "a1b2" })

    private val folder get() = File(root, "2026/2026-12-20_quartz-necklace_a1b2")

    /** Quartz necklace with 01.jpg, 02.mp4 and 03.jpg, each file holding its own name. */
    private fun quartz(): Listings = listings().apply {
        create(ListingForm("Quartz necklace"))
        listOf(Shot.Photo, Shot.Video, Shot.Photo).forEachIndexed { i, shot ->
            val capture = newCapture("a1b2", shot)
            capture.writeText("%02d.%s".format(i + 1, shot.extension))
            if (shot == Shot.Photo) addPhoto("a1b2", capture) else addVideo("a1b2", capture)
        }
    }

    @Test
    fun `replacing a photo writes the new image over the original, same name and same place`() {
        val listings = quartz()
        val json = File(folder, "listing.json").readText()

        val listing = listings.replacePhoto("a1b2", "03.jpg") { it.writeText("edited") }

        assertEquals("edited", File(folder, "03.jpg").readText())
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg"), listing.photos)
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg"), listings.get("a1b2")!!.photos)
        assertEquals(json, File(folder, "listing.json").readText())
        assertEquals("01.jpg", File(folder, "01.jpg").readText())
    }

    @Test
    fun `the new image is written beside the original first, hidden, and nothing is left behind`() {
        val listings = quartz()
        var written: File? = null

        listings.replacePhoto("a1b2", "01.jpg") { file ->
            written = file
            assertEquals(folder, file.parentFile)
            assertEquals('.', file.name.first())
            // The original is still there, untouched, while the new image is written.
            assertEquals("01.jpg", File(folder, "01.jpg").readText())
            file.writeText("edited")
        }

        assertEquals(false, written!!.exists())
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `if writing the new image fails, the original is kept as it was and nothing is left behind`() {
        val listings = quartz()
        val before = File(folder, "01.jpg").readBytes()

        assertThrows(IOException::class.java) {
            listings.replacePhoto("a1b2", "01.jpg") { file ->
                file.writeText("half")
                throw IOException("Disk full")
            }
        }

        assertArrayEquals(before, File(folder, "01.jpg").readBytes())
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg", "listing.json"), folder.list()!!.sorted())
    }

    @Test
    fun `only a photo of the listing can be replaced`() {
        val listings = quartz()
        assertThrows(IllegalArgumentException::class.java) { listings.replacePhoto("a1b2", "09.jpg") { it.writeText("x") } }
        assertThrows(IllegalArgumentException::class.java) { listings.replacePhoto("a1b2", "02.mp4") { it.writeText("x") } }
        assertThrows(IllegalStateException::class.java) { listings.replacePhoto("zzzz", "01.jpg") { it.writeText("x") } }
        assertEquals("02.mp4", File(folder, "02.mp4").readText())
    }

    @Test
    fun `the editor counts only photos, in the listing's order`() {
        val names = listOf("01.jpg", "02.mp4", "03.jpg", "04.jpg")
        assertEquals("Photo 1 of 3", editorTitle(names, "01.jpg"))
        assertEquals("Photo 2 of 3", editorTitle(names, "03.jpg"))
        assertEquals("Photo 3 of 3", editorTitle(names, "04.jpg"))
        assertEquals("Photo 1 of 1", editorTitle(listOf("05.jpg"), "05.jpg"))
    }

    @Test
    fun `there is no editor title for a video or a photo that isn't there`() {
        assertNull(editorTitle(listOf("01.jpg", "02.mp4"), "02.mp4"))
        assertNull(editorTitle(listOf("01.jpg"), "07.jpg"))
    }
}
