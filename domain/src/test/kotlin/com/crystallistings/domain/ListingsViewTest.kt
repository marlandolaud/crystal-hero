package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ListingsViewTest {

    @Test
    fun `no listings shows the empty state`() {
        assertEquals(ListingsView.Empty, listingsView(emptyList()))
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
