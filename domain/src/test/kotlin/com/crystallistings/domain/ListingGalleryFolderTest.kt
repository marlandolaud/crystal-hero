package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Which gallery folder a saved listing's photos go into. */
class ListingGalleryFolderTest {

    @TempDir
    lateinit var root: File

    @Test
    fun `it has the listing's own date and its saved description`() {
        // 03:30 UTC on the 28th is still the 27th where she is.
        val clock = Clock.fixed(Instant.parse("2026-12-28T03:30:00Z"), ZoneId.of("America/Chicago"))
        val listings = Listings(root, InMemoryListingIndex(), clock)
        val id = (listings.create(ListingForm("Quartz", "Clear quartz")) as SaveResult.Saved).listing.id

        assertEquals("2026-12-27 Clear quartz", listings.galleryFolder(id))
        listings.update(id, ListingForm("Quartz", ""))
        assertEquals("2026-12-27 Quartz", listings.galleryFolder(id))
    }
}
