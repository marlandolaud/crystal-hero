package com.crystallistings.app.gallery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.domain.folderOnPhone
import com.crystallistings.domain.galleryFolderLabel
import com.crystallistings.domain.whyNotGalleryFolder
import java.io.File

/** Android's documents provider for the phone's own storage. */
private const val PHONE_STORAGE = "com.android.externalstorage.documents"

/** The folder new gallery copies go in, as set in Settings: Pictures until she picks one in Android's folder picker. */
class GalleryFolder(private val context: Context, private val settings: SettingsStore) {

    private val tree get() = settings.galleryFolder?.let(Uri::parse)

    /** Whether she has picked one. */
    val picked: Boolean get() = tree != null

    /** What it is called on screen, e.g. Pictures/For sale. */
    val label: String get() = galleryFolderLabel(tree?.let(::pathOf) ?: Environment.DIRECTORY_PICTURES)

    /** The folder itself, for the folder picker to open at. */
    val document: Uri
        get() = tree?.let { DocumentsContract.buildDocumentUri(PHONE_STORAGE, DocumentsContract.getTreeDocumentId(it)) }
            ?: DocumentsContract.buildDocumentUri(PHONE_STORAGE, "primary:${Environment.DIRECTORY_PICTURES}")

    /**
     * Makes [tree], from the folder picker, the gallery folder, keeping the app's access to it after a restart.
     * Access to the one before is kept too: listings may have copies there. Returns null, or why it can't be used;
     * then nothing has changed.
     */
    fun pick(tree: Uri): String? {
        val why = whyNotGalleryFolder(pathOf(tree)) { File(fileAt(it), ".nomedia").exists() }
        if (why != null) return why
        context.contentResolver.takePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        settings.galleryFolder = tree.toString()
        return null
    }

    /** Goes back to Pictures. */
    fun usePictures() {
        settings.galleryFolder = null
    }

    /** Where [tree] is in the phone's own storage, or null if it is somewhere else. */
    private fun pathOf(tree: Uri): String? =
        if (tree.authority == PHONE_STORAGE) folderOnPhone(DocumentsContract.getTreeDocumentId(tree)) else null
}
