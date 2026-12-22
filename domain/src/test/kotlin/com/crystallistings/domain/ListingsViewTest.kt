package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ListingsViewTest {

    @Test
    fun `no listings shows the empty state`() {
        assertEquals(ListingsView.Empty, listingsView(emptyList()))
    }

    @Test
    fun `a search that finds nothing says so plainly`() {
        assertEquals(ListingsView.NoMatches("No listings match “quartz”"), listingsView(emptyList(), Search("  quartz ")))
    }

    @Test
    fun `the chips read All, On phone, On share and Sold, in that order`() {
        assertEquals(listOf("All", "On phone", "On share", "Sold"), StatusFilter.entries.map { it.label })
    }

    @Test
    fun `the no-matches message is the text the screen shows`() {
        assertEquals("No listings match “zzz”", (listingsView(emptyList(), Search("zzz")) as ListingsView.NoMatches).message)
    }

    @Test
    fun `a chip that finds nothing says where there are none`() {
        assertEquals(ListingsView.NoMatches("No listings on the phone"), listingsView(emptyList(), Search(filter = StatusFilter.OnPhone)))
        assertEquals(ListingsView.NoMatches("No listings on the share"), listingsView(emptyList(), Search(filter = StatusFilter.OnShare)))
    }

    @Test
    fun `a search and a chip that find nothing say both`() {
        assertEquals(
            ListingsView.NoMatches("No listings on the share match “rose quartz”"),
            listingsView(emptyList(), Search("rose quartz", StatusFilter.OnShare)),
        )
    }

    @Test
    fun `blank search text with All is no search, so nothing found means no listings yet`() {
        assertEquals(ListingsView.Empty, listingsView(emptyList(), Search("   ")))
    }

    @Test
    fun `listings found by a search are shown`() {
        val found = listOf(ListingSummary("Quartz necklace"))

        assertEquals(ListingsView.Showing(found), listingsView(found, Search("quartz", StatusFilter.OnPhone)))
    }

    @Test
    fun `listings are shown in the order given`() {
        val listings = listOf(ListingSummary("Quartz necklace"), ListingSummary("Citrine point"))

        val view = listingsView(listings) as ListingsView.Showing

        assertEquals(listOf("Quartz necklace", "Citrine point"), view.listings.map { it.title })
    }

    @Test
    fun `a listing being sent shows how far along it is, others keep their status`() {
        val listings = listOf(ListingSummary("Quartz necklace", id = "a1b2"), ListingSummary("Citrine point", id = "c3d4"))

        val shown = withSending(listings, mapOf("a1b2" to Sending.Uploading(5, 8)))

        assertEquals(listOf("Uploading 5 of 8", "On phone"), shown.map { it.status })
    }

    @Test
    fun `a listing waiting for the server says it is waiting for home Wi-Fi`() {
        val shown = withSending(listOf(ListingSummary("Quartz necklace", id = "a1b2")), mapOf("a1b2" to Sending.Waiting))

        assertEquals("Waiting for home Wi-Fi", shown.single().status)
    }

    @Test
    fun `a listing that couldn't be sent says why`() {
        val failed = Sending.Failed("Wrong username or password")

        val shown = withSending(listOf(ListingSummary("Quartz necklace", id = "a1b2")), mapOf("a1b2" to failed))

        assertEquals("Couldn't send: Wrong username or password", shown.single().status)
    }

    @Test
    fun `a listing that couldn't be sent for no known reason just says so`() {
        assertEquals("Couldn't send", Sending.Failed(null).label)
    }
}
