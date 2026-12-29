package com.crystallistings.domain

/** The platforms she can say a listing is posted on, in the order the screens and listing.json give them. */
val postingPlatforms = listOf(Platform.FacebookMarketplace, Platform.Depop, Platform.Mercari)

/** What a "Posted on" button calls this platform: short enough for three to share a row. */
val Platform.shortLabel: String get() = if (this == Platform.FacebookMarketplace) "Facebook" else label

/** The letter in this platform's circle on Listings. */
val Platform.letter: String get() = label.take(1)

/** These platforms with [platform] turned [on] or off, in the order of [postingPlatforms]. */
fun List<Platform>.with(platform: Platform, on: Boolean): List<Platform> =
    postingPlatforms.filter { if (it == platform) on else it in this }

/** The platforms listing.json's `postedOn` [names]; any not among [postingPlatforms] is ignored. */
internal fun postedOn(names: List<String>): List<Platform> = postingPlatforms.filter { it.json in names }

/** [platforms] in words, for a screen reader: "Posted on Facebook Marketplace and Mercari"; null when there are none. */
internal fun postedOnText(platforms: List<Platform>): String? {
    val labels = platforms.map { it.label }
    if (labels.size < 2) return labels.firstOrNull()?.let { "Posted on $it" }
    return "Posted on ${labels.dropLast(1).joinToString(", ")} and ${labels.last()}"
}
