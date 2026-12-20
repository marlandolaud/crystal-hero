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
}
