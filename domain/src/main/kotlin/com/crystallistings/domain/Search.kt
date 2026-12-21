package com.crystallistings.domain

/**
 * The Listings screen's status filter chips: each keeps the listings kept in its [status] (All, none: every
 * listing). [label] is what the chip says, [where] how a message says it ("on the phone").
 */
enum class StatusFilter(private val status: ListingStatus?, val where: String?) {
    All(null, null),
    OnPhone(ListingStatus.Draft, "on the phone"),
    OnShare(ListingStatus.Uploaded, "on the share"),
    ;

    val label: String get() = status?.label ?: "All"

    fun keeps(listing: Listing): Boolean = status == null || listing.status == status
}

/** What she is looking for on the Listings screen: words typed into the search bar, and a status chip. */
data class Search(val text: String = "", val filter: StatusFilter = StatusFilter.All)
