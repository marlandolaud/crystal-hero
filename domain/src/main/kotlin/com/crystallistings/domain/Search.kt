package com.crystallistings.domain

/**
 * The Listings screen's status filter chips: [label] is what the chip says, [where] how a message says it ("on the
 * phone"). All keeps every listing; Sold keeps those sold; On phone and On share keep the unsold ones kept there.
 */
enum class StatusFilter(val label: String, val where: String?, private val keep: (Listing) -> Boolean) {
    All("All", null, { true }),
    OnPhone(ListingStatus.Draft.label, "on the phone", { it.sale == null && it.status == ListingStatus.Draft }),
    OnShare(ListingStatus.Uploaded.label, "on the share", { it.sale == null && it.status == ListingStatus.Uploaded }),
    Sold(SOLD, "sold", { it.sale != null }),
    ;

    fun keeps(listing: Listing): Boolean = keep(listing)
}

/** How the screens show a listing that has sold, wherever it is kept. */
const val SOLD = "Sold"

/** What she is looking for on the Listings screen: words typed into the search bar, and a status chip. */
data class Search(val text: String = "", val filter: StatusFilter = StatusFilter.All)
