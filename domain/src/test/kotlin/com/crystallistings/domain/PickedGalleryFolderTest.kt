package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The folder she picks for gallery copies: where it is, what it's called on screen, and which are refused. */
class PickedGalleryFolderTest {

    private val nowhere: (String) -> Boolean = { false }

    @Test
    fun `a folder in the phone's own storage is known by its path there`() {
        assertEquals("Pictures/For sale", folderOnPhone("primary:Pictures/For sale"))
        assertEquals("DCIM", folderOnPhone("primary:DCIM"))
    }

    @Test
    fun `a name with a colon in it is kept whole`() {
        assertEquals("Pictures/a:b", folderOnPhone("primary:Pictures/a:b"))
    }

    @Test
    fun `the whole of the phone's storage is an empty path`() {
        assertEquals("", folderOnPhone("primary:"))
    }

    @Test
    fun `the picker's Documents shortcut is the phone's Documents folder`() {
        assertEquals("Documents", folderOnPhone("home:"))
        assertEquals("Documents/For sale", folderOnPhone("home:For sale"))
    }

    @Test
    fun `a folder on an SD card isn't on the phone`() {
        assertNull(folderOnPhone("1A2B-3C4D:Pictures"))
        assertNull(folderOnPhone("primary"))
    }

    @Test
    fun `it is shown by its path, and the whole storage by name`() {
        assertEquals("Pictures/For sale", galleryFolderLabel("Pictures/For sale"))
        assertEquals("Phone storage", galleryFolderLabel(""))
    }

    @Test
    fun `a plain folder is accepted, and so is DCIM`() {
        assertNull(whyNotGalleryFolder("Pictures/For sale", nowhere))
        assertNull(whyNotGalleryFolder("DCIM", nowhere))
        assertNull(whyNotGalleryFolder("Shop v1.2", nowhere))
        assertNull(whyNotGalleryFolder("", nowhere))
    }

    @Test
    fun `a folder that isn't on the phone is refused`() {
        assertEquals("Pick a folder in the phone's own storage, not on an SD card or in the cloud.", whyNotGalleryFolder(null, nowhere))
    }

    @Test
    fun `a folder whose name or a parent's starts with a dot is refused`() {
        val hidden = "Galleries don't show what's in that folder. Pick another."
        assertEquals(hidden, whyNotGalleryFolder(".shop", nowhere))
        assertEquals(hidden, whyNotGalleryFolder("Pictures/.shop", nowhere))
        assertEquals(hidden, whyNotGalleryFolder("Pictures/.shop/Quartz", nowhere))
    }

    @Test
    fun `a folder is refused if it or any parent holds a nomedia file`() {
        val hidden = "Galleries don't show what's in that folder. Pick another."
        listOf("", "Pictures", "Pictures/Shop", "Pictures/Shop/Quartz").forEach { marked ->
            assertEquals(hidden, whyNotGalleryFolder("Pictures/Shop/Quartz") { it == marked }, marked)
        }
    }

    @Test
    fun `a nomedia file in some other folder doesn't matter`() {
        val asked = mutableListOf<String>()

        assertNull(whyNotGalleryFolder("Pictures/Shop") { asked += it; false })

        assertEquals(setOf("", "Pictures", "Pictures/Shop"), asked.toSet())
    }
}
