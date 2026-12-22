package com.crystallistings.domain

/** Test stand-in for the Room index: holds whatever it is given, in no particular order. */
class InMemoryListingIndex : ListingIndex {
    private val byId = linkedMapOf<String, Listing>()

    override fun put(listing: Listing) {
        byId[listing.id] = listing
    }

    override fun all(): List<Listing> = byId.values.reversed()

    override fun search(text: String): List<Listing> {
        val wanted = words(text)
        return all().filter { listing ->
            val have = words("${listing.title} ${listing.description}")
            wanted.all { word -> have.any { it.startsWith(word) } }
        }
    }

    private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    override fun replaceAll(listings: List<Listing>) {
        byId.clear()
        listings.forEach { put(it) }
    }

    override fun remove(id: String) {
        byId.remove(id)
    }
}
