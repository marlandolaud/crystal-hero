package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.system.measureTimeMillis

/** Search and the status filter on the Listings screen. */
class ListingSearchTest {

    @TempDir
    lateinit var root: File

    private val index = InMemoryListingIndex()
    private val now = Instant.parse("2026-12-20T15:30:00Z")
    private val listings by lazy { Listings(root, index, Clock.fixed(now, ZoneId.of("America/New_York"))) }

    private var age = 0L

    /** Puts a listing in the index, each one older than the last. */
    private fun listing(title: String, description: String = "", status: ListingStatus = ListingStatus.Draft) {
        age += 60
        index.put(Listing(title.lowercase().replace(' ', '-'), title, description, null, now.minusSeconds(age), emptyList(), status))
    }

    private fun titles(search: Search) = listings.summaries(search).map { it.title }

    @Test
    fun `search finds listings with the word in the title or description`() {
        listing("Quartz necklace")
        listing("Citrine point")
        listing("Silver pendant", description = "Rose quartz on a chain")

        assertEquals(listOf("Quartz necklace", "Silver pendant"), titles(Search("quartz")))
    }

    @Test
    fun `the On phone and On share chips show only listings kept there`() {
        listing("Quartz necklace")
        listing("Citrine point", status = ListingStatus.Uploaded)
        listing("Amethyst cluster")

        assertEquals(listOf("Quartz necklace", "Amethyst cluster"), titles(Search(filter = StatusFilter.OnPhone)))
        assertEquals(listOf("Citrine point"), titles(Search(filter = StatusFilter.OnShare)))
        assertEquals(listOf("Quartz necklace", "Citrine point", "Amethyst cluster"), titles(Search(filter = StatusFilter.All)))
    }

    @Test
    fun `a chip narrows a search`() {
        listing("Quartz necklace")
        listing("Rose quartz tower", status = ListingStatus.Uploaded)
        listing("Citrine point", status = ListingStatus.Uploaded)

        assertEquals(listOf("Rose quartz tower"), titles(Search("quartz", StatusFilter.OnShare)))
    }

    @Test
    fun `searching stays fast with a thousand listings on the phone`() {
        var n = 0
        val many = Listings(root, index, Clock.fixed(now, ZoneId.of("America/New_York")), newId = { "id${n++}" })
        repeat(1_000) { i -> many.create(ListingForm(if (i % 4 == 0) "Rose quartz tower $i" else "Amethyst cluster $i")) }
        many.summaries(Search("quartz")) // warm up

        val slowest = (1..5).maxOf { measureTimeMillis { many.summaries(Search("quartz", StatusFilter.OnPhone)) } }

        assertEquals(250, many.summaries(Search("quartz")).size)
        assertTrue(slowest < 200, "Slowest search took $slowest ms")
    }
}
