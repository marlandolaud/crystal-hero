package com.crystallistings.domain

import java.io.File
import java.time.LocalDate

/**
 * The phone's shared gallery, where other apps' photo pickers look. Each listing's copies go in a folder of their own;
 * which folder is whose is remembered on this phone only.
 */
interface Gallery {
    /** Whether any of listing [id]'s copies are in the gallery: false again once she has deleted them all there. */
    fun has(id: String): Boolean

    /**
     * Copies listing [id]'s [files], in her order and unchanged, into a gallery folder called [folder], numbered if
     * another listing has that name. Throws, leaving none of them there, if any can't be copied. Does nothing if the
     * listing already has copies.
     */
    fun copy(id: String, folder: String, files: List<File>)

    /**
     * Deletes listing [id]'s copies from the gallery and nothing else; does nothing if it has none. Throws if any
     * can't be deleted; those left can be tried again.
     */
    fun remove(id: String)
}

/** The longest a folder's name may be after its date. */
private const val MAX_NAME = 60

private val spaces = Regex("[\\s\\p{Z}]+")

/** What Android won't have in a file name. */
private val forbidden = Regex("[\"*/:<>?\\\\|\\p{Cntrl}]")

/**
 * What a listing's gallery folder is called: its [date] and [description], made safe as a file name, e.g.
 * 2026-12-27 Clear quartz from Arkansas. A description with no letter or digit in it gives way to the [title].
 */
fun galleryFolderName(date: LocalDate, description: String, title: String): String {
    val name = listOf(description, title).map(::fileNameFrom).firstOrNull { it.any(Char::isLetterOrDigit) }
    return "$date ${name ?: "Listing"}"
}

/** [text] on one line, without characters file names can't have, cut after a word to at most [MAX_NAME] characters. */
private fun fileNameFrom(text: String): String {
    val clean = text.replace(spaces, " ").replace(forbidden, "").replace(spaces, " ").trim()
    return cut(clean).trimEnd('.', ' ')
}

private fun cut(text: String): String {
    if (text.length <= MAX_NAME) return text
    // One further than fits: a space there means the last word fits exactly.
    val lastSpace = text.lastIndexOf(' ', MAX_NAME)
    if (lastSpace > 0) return text.substring(0, lastSpace)
    // One very long word. An emoji is two chars, never to be split.
    return text.substring(0, if (text[MAX_NAME - 1].isHighSurrogate()) MAX_NAME - 1 else MAX_NAME)
}

/** [name], or [name] with the first free number after it, e.g. " (2)", if it is [taken] (whatever its case). */
fun unusedFolder(name: String, taken: Collection<String>): String =
    (sequenceOf(name) + generateSequence(2) { it + 1 }.map { "$name ($it)" })
        .first { candidate -> taken.none { it.equals(candidate, ignoreCase = true) } }

/** What a listing's files, by [names] in her order, are called in the gallery, so they sort in that order: 01.jpg, 02.mp4. */
fun galleryFileNames(names: List<String>): List<String> {
    val digits = maxOf(2, names.size.toString().length)
    return names.mapIndexed { i, name ->
        "${(i + 1).toString().padStart(digits, '0')}.${name.substringAfterLast('.').lowercase()}"
    }
}

/**
 * Why a listing with [files] photos and videos can't be copied to the gallery, or null if it can. Files that have
 * left the phone don't stop it: they are brought back from the share first.
 */
fun whyNoGallery(files: Int): String? = if (files == 0) "Take photos to copy them to the gallery" else null
