package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Ticket 25: the status chips on Listings can be picked together, and Listings shows what matches any of them. */
class StatusChipsTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val now = Instant.parse("2026-12-20T15:30:00Z")
    private val listings by lazy { Listings(root, index, Clock.fixed(now, ZoneId.of("America/New_York"))) }

    private var age = 0L

    /** Puts a listing in the index, each one older than the last. */
    private fun listing(title: String, status: ListingStatus = ListingStatus.Draft, sold: Boolean = false) {
        age += 60
        val sale = if (sold) Sale(LocalDate.of(2026, 12, 19), Platform.Depop, BigDecimal("20"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO) else null
        index.put(
            Listing(title.lowercase().replace(' ', '-'), title, "", null, now.minusSeconds(age), emptyList(), status, sale = sale),
        )
    }

    private fun titles(search: Search) = listings.summaries(search).map { it.title }

    @Test
    fun `On phone and Sold together keep the unsold drafts and every sold listing`() {
        listing("Quartz necklace")
        listing("Citrine point", status = ListingStatus.Uploaded)
        listing("Amethyst ring", sold = true)
        listing("Rose quartz tower", status = ListingStatus.Uploaded, sold = true)

        assertEquals(
            listOf("Quartz necklace", "Amethyst ring", "Rose quartz tower"),
            titles(Search(filters = setOf(StatusFilter.OnPhone, StatusFilter.Sold))),
        )
    }

    @Test
    fun `with several chips picked, finding nothing names each place in chip order`() {
        val sold = Search(filters = setOf(StatusFilter.Sold, StatusFilter.OnPhone))
        val three = Search("quartz", setOf(StatusFilter.Sold, StatusFilter.OnShare, StatusFilter.OnPhone))

        assertEquals(ListingsView.NoMatches("No listings on the phone or sold"), listingsView(emptyList(), sold))
        assertEquals(
            ListingsView.NoMatches("No listings on the phone, on the share or sold match “quartz”"),
            listingsView(emptyList(), three),
        )
    }

    @Test
    fun `picking a chip adds it to those picked and turns All off`() {
        val phone = Search("rose").toggle(StatusFilter.OnPhone)
        val both = phone.toggle(StatusFilter.Sold)

        assertEquals(Search("rose", setOf(StatusFilter.OnPhone)), phone)
        assertEquals(Search("rose", setOf(StatusFilter.OnPhone, StatusFilter.Sold)), both)
        assertEquals(listOf(false, true, false, true), StatusFilter.entries.map(both::isPicked))
    }

    @Test
    fun `tapping a picked chip turns it off, and turning off the last one gives All`() {
        val both = Search(filters = setOf(StatusFilter.OnPhone, StatusFilter.Sold))

        assertEquals(Search(filters = setOf(StatusFilter.Sold)), both.toggle(StatusFilter.OnPhone))
        assertEquals(Search(), both.toggle(StatusFilter.OnPhone).toggle(StatusFilter.Sold))
        assertEquals(listOf(true, false, false, false), StatusFilter.entries.map(Search()::isPicked))
    }

    @Test
    fun `tapping All turns the other chips off`() {
        val three = Search("rose", setOf(StatusFilter.OnPhone, StatusFilter.OnShare, StatusFilter.Sold))

        assertEquals(Search("rose"), three.toggle(StatusFilter.All))
        assertEquals(Search("rose"), Search("rose").toggle(StatusFilter.All))
    }

    @Test
    fun `the All chip on its own is no status filter`() {
        assertEquals(Search("rose"), Search("rose", StatusFilter.All))
    }

    @Test
    fun `no chip, or all three, keeps everything, and search text still narrows it`() {
        listing("Quartz necklace")
        listing("Citrine point", status = ListingStatus.Uploaded)
        listing("Rose quartz tower", status = ListingStatus.Uploaded, sold = true)
        val every = listOf("Quartz necklace", "Citrine point", "Rose quartz tower")

        assertEquals(every, titles(Search()))
        assertEquals(every, titles(Search(filters = setOf(StatusFilter.OnPhone, StatusFilter.OnShare, StatusFilter.Sold))))
        assertEquals(listOf("Rose quartz tower"), titles(Search("quartz", setOf(StatusFilter.OnShare, StatusFilter.Sold))))
    }

    @Test
    fun `All is never one of the chips picked, since it means none is`() {
        assertThrows<IllegalArgumentException> { Search(filters = setOf(StatusFilter.All, StatusFilter.Sold)) }
    }
}
