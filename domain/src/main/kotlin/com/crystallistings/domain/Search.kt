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

/**
 * What she is looking for on the Listings screen: words typed into the search bar, and the status chips picked.
 * [filters] holds the chips picked other than All; empty means All, no status filter. A listing is kept when it matches any.
 */
data class Search(val text: String = "", val filters: Set<StatusFilter> = emptySet()) {
    init {
        require(StatusFilter.All !in filters) { "All means no chip is picked; leave filters empty" }
    }

    /** A search with the one chip [filter] picked. */
    constructor(text: String = "", filter: StatusFilter) : this(text, setOf(filter) - StatusFilter.All)

    /** Where the chips picked look, in chip order, as a message says it ("on the phone or sold"); null for All. */
    val where: String?
        get() {
            val places = StatusFilter.entries.filter { it in filters }.mapNotNull { it.where }
            if (places.isEmpty()) return null
            if (places.size == 1) return places.single()
            return places.dropLast(1).joinToString(", ") + " or " + places.last()
        }

    /** The search after tapping [filter]: All turns the others off; any other chip turns on or off. */
    fun toggle(filter: StatusFilter): Search = when {
        filter == StatusFilter.All -> copy(filters = emptySet())
        filter in filters -> copy(filters = filters - filter)
        else -> copy(filters = filters + filter)
    }

    /** Whether [filter]'s chip shows as picked: All when no other chip is. */
    fun isPicked(filter: StatusFilter): Boolean = if (filter == StatusFilter.All) filters.isEmpty() else filter in filters

    /** Whether the chips picked keep [listing]. */
    fun keeps(listing: Listing): Boolean = filters.isEmpty() || filters.any { it.keeps(listing) }
}
