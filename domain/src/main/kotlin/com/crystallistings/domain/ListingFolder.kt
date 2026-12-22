package com.crystallistings.domain

import java.text.Normalizer
import java.time.LocalDate

private const val MAX_SLUG = 48

/**
 * A listing's or purchase's folder name: date, slugged title (or purchase name) and short id, e.g.
 * 2026-12-20_quartz-necklace_a1b2.
 */
internal fun folderName(date: LocalDate, title: String, id: String): String = "${date}_${slug(title)}_$id"

/** The id at the end of a listing's or purchase's folder name. */
internal fun idOfFolder(name: String): String = name.substringAfterLast('_')

/** The date at the start of a listing folder's name. */
internal fun dateOfFolder(name: String): LocalDate = LocalDate.parse(name.substringBefore('_'))

private fun slug(title: String): String {
    val words = Normalizer.normalize(title, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")
        .lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.isNotEmpty() }
    if (words.isEmpty()) return "listing"
    var slug = words.first().take(MAX_SLUG)
    for (word in words.drop(1)) {
        if (slug.length + 1 + word.length > MAX_SLUG) break
        slug += "-$word"
    }
    return slug
}
