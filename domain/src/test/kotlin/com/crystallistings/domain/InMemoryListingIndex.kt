package com.crystallistings.domain

/** Test stand-in for the Room index: holds whatever it is given, in no particular order. */
class InMemoryListingIndex : ListingIndex {
    private val byId = linkedMapOf<String, Listing>()

    override fun put(listing: Listing) {
        byId[listing.id] = listing
    }

    override fun all(): List<Listing> = byId.values.reversed()

    override fun replaceAll(listings: List<Listing>) {
        byId.clear()
        listings.forEach { put(it) }
    }
}
