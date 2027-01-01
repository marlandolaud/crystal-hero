package com.crystallistings.domain

import java.io.IOException

/** The gallery folder she picked is gone, or the app may no longer write to it; nothing was copied. */
class GalleryFolderUnusable(cause: Throwable? = null) :
    IOException("Your gallery folder can't be used any more. Pick another in Settings.", cause)

/**
 * Where on the phone's own storage the folder Android's picker calls [documentId] is, e.g. Pictures/For sale, or null
 * if it is somewhere else, such as an SD card. The whole storage is an empty path.
 */
fun folderOnPhone(documentId: String): String? {
    val path = documentId.substringAfter(':', missingDelimiterValue = "")
    return when (documentId.substringBefore(':', missingDelimiterValue = "")) {
        "primary" -> path
        // Older versions' shortcut to the Documents folder.
        "home" -> "Documents/$path".trimEnd('/')
        else -> null
    }
}

/** What the gallery folder at [path] is called on screen. */
fun galleryFolderLabel(path: String): String = path.ifEmpty { "Phone storage" }

/**
 * Why the folder at [path] (see [folderOnPhone]) can't be the gallery folder, or null if it can: galleries pass over
 * one whose name, or a parent's, starts with a dot, and one that has a .nomedia file in it or in a parent, which
 * [hasNoMedia] tells for a path.
 */
fun whyNotGalleryFolder(path: String?, hasNoMedia: (path: String) -> Boolean): String? {
    if (path == null) return "Pick a folder in the phone's own storage, not on an SD card or in the cloud."
    val names = path.split('/')
    val itAndParents = listOf("") + names.indices.map { names.take(it + 1).joinToString("/") }
    val hidden = names.any { it.startsWith(".") } || itAndParents.any(hasNoMedia)
    return if (hidden) "Galleries don't show what's in that folder. Pick another." else null
}
