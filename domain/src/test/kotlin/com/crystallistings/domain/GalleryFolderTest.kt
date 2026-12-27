package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** The name of the gallery folder a listing's photos and videos are copied into. */
class GalleryFolderTest {

    private val date = LocalDate.of(2026, 12, 27)

    private fun name(description: String, title: String = "Quartz point") = galleryFolderName(date, description, title)

    @Test
    fun `it is the listing's date then its description`() {
        assertEquals("2026-12-27 Clear quartz from Arkansas", name("Clear quartz from Arkansas"))
    }

    @Test
    fun `line breaks and runs of spaces become one space`() {
        assertEquals("2026-12-27 Clear quartz From Arkansas", name("  Clear  quartz\r\n\n\tFrom\u00A0 Arkansas \n"))
    }

    @Test
    fun `characters file names can't have are dropped`() {
        assertEquals("2026-12-27 Quartz 34 inch AB tip", name("Quartz: 3/4 \"inch\" <A|B> * \\tip?\u0007\u007F"))
    }

    @Test
    fun `letters from any language and emoji are kept`() {
        assertEquals("2026-12-27 Cuarzo rosé 水晶 ✨", name("Cuarzo rosé 水晶 ✨"))
    }

    @Test
    fun `a long description is cut after the last word that fits in 60 characters`() {
        // "…necklace" ends at 59 characters; "on" would make it 62.
        val fits = "Clear quartz point from Arkansas wrapped in a wire necklace"
        assertEquals("2026-12-27 $fits", name("$fits on a silver chain"))
    }

    @Test
    fun `a description of exactly 60 characters is kept whole`() {
        val sixty = "Clear quartz point from Arkansas, wrapped in a wire necklace"
        assertEquals(60, sixty.length)
        assertEquals("2026-12-27 $sixty", name(sixty))
        assertEquals("2026-12-27 $sixty", name("$sixty too"))
        assertEquals("2026-12-27 Clear quartz point from Arkansas, wrapped in a wire", name("${sixty}s"))
    }

    @Test
    fun `one word longer than 60 characters is cut, never through the middle of a character`() {
        assertEquals("2026-12-27 " + "a".repeat(60), name("a".repeat(70)))
        assertEquals("2026-12-27 " + "a".repeat(59), name("a".repeat(59) + "💎".repeat(5)))
    }

    @Test
    fun `it never ends with a dot or a space`() {
        assertEquals("2026-12-27 Clear quartz", name("Clear quartz . .."))
        assertEquals("2026-12-27 Clear quartz", name("Clear quartz... " + "b".repeat(60)))
    }

    @Test
    fun `with a blank description the title is used`() {
        assertEquals("2026-12-27 Quartz point", name(" \n "))
    }

    @Test
    fun `with a description of only symbols the title is used`() {
        assertEquals("2026-12-27 Quartz point", name("*** ✨ !!"))
    }

    @Test
    fun `the title is made safe too`() {
        assertEquals("2026-12-27 Quartz points", name("", title = "Quartz / points."))
    }

    @Test
    fun `with nothing usable in either it is the date and Listing`() {
        assertEquals("2026-12-27 Listing", name("", title = "***"))
    }

    @Test
    fun `a name another listing has gets a number`() {
        assertEquals("Quartz (2)", unusedFolder("Quartz", listOf("Amethyst", "Quartz")))
        assertEquals("Quartz (3)", unusedFolder("Quartz", listOf("Quartz (2)", "Quartz")))
    }

    @Test
    fun `a name differing only in case is taken, as the phone's storage ignores case`() {
        assertEquals("Quartz (2)", unusedFolder("Quartz", listOf("QUARTZ")))
    }

    @Test
    fun `a name no other listing has is used as it is`() {
        assertEquals("Quartz", unusedFolder("Quartz", listOf("Amethyst", "Quartz (2)")))
    }

    @Test
    fun `files are numbered in her order, whatever they were called`() {
        assertEquals(listOf("01.jpg", "02.mp4", "03.jpg"), galleryFileNames(listOf("05.jpg", "02.MP4", "01.jpg")))
    }

    @Test
    fun `from 100 files on every number has three digits, so the names still sort in order`() {
        val names = galleryFileNames(List(100) { "x.jpg" })

        assertEquals("001.jpg", names.first())
        assertEquals("100.jpg", names.last())
        assertEquals("99.jpg", galleryFileNames(List(99) { "x.jpg" }).last())
    }

    @Test
    fun `a listing with photos can be copied, on the phone or brought back from the share`() {
        assertNull(whyNoGallery(files = 1))
    }

    @Test
    fun `a listing with no photos can't be copied, and says to take some`() {
        assertEquals("Take photos to copy them to the gallery", whyNoGallery(files = 0))
    }
}
