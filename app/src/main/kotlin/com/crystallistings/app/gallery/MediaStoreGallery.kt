package com.crystallistings.app.gallery

import android.content.Context
import android.os.Build
import com.crystallistings.domain.Gallery
import com.crystallistings.domain.galleryFileNames
import com.crystallistings.domain.isVideo
import com.crystallistings.domain.unusedFolder
import java.io.File
import java.io.IOException

/** One listing's folder in the gallery and the names its copies were given there. */
internal data class Album(val folder: String, val names: List<String>)

internal fun mimeType(name: String) = if (isVideo(name)) "video/mp4" else "image/jpeg"

/** Puts albums in the phone's shared storage; how depends on the Android version. */
internal interface Albums {
    /** Folders to keep out of, besides those of her other listings. */
    fun inUse(): List<String> = emptyList()

    fun has(album: Album): Boolean

    /** Copies [files] in, one per name in [album], all or none; other apps see none of them until every one is whole. */
    fun write(album: Album, files: List<File>)

    /** Deletes [album]'s copies, and any half written when the app was killed, as far as it can. */
    fun delete(album: Album)
}

/**
 * The gallery, through Android's MediaStore. Which listing has which folder is kept in the app's preferences, on this
 * phone only. One call at a time, so asking or removing while a copy is under way waits for it.
 */
class MediaStoreGallery(private val context: Context) : Gallery {
    private val kept by lazy { context.getSharedPreferences("gallery", Context.MODE_PRIVATE) }
    private val albums: Albums by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ScopedAlbums(context) else FileAlbums(context)
    }

    @Synchronized
    override fun has(id: String): Boolean = album(id)?.let(albums::has) ?: false

    @Synchronized
    override fun copy(id: String, folder: String, files: List<File>) {
        if (has(id)) return
        // None showing, but a copy cut short by the app being killed leaves half-written files.
        album(id)?.let(albums::delete)
        // Kept even for a listing whose copies she deleted in her gallery app: she may bring them back from its trash.
        val others = kept.all.keys.filter { it != id }.mapNotNull { album(it)?.folder }
        val album = Album(unusedFolder(folder, others + albums.inUse()), galleryFileNames(files.map { it.name }))
        // Before the copies are there, so none is ever left with nothing in the app to remove it.
        keep(id, album)
        try {
            albums.write(album, files)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            if (!albums.has(album)) forget(id)
            throw e
        }
    }

    @Synchronized
    override fun remove(id: String) {
        val album = album(id) ?: return
        albums.delete(album)
        if (albums.has(album)) throw IOException("Couldn't delete every copy in ${album.folder}")
        forget(id)
    }

    /** Listing [id]'s album: the folder, then its file names, a line each (no file name has a line break). */
    private fun album(id: String): Album? =
        kept.getString(id, null)?.lines()?.let { Album(it.first(), it.drop(1)) }

    private fun keep(id: String, album: Album) {
        val saved = kept.edit().putString(id, (listOf(album.folder) + album.names).joinToString("\n")).commit()
        if (!saved) throw IOException("Couldn't note the gallery folder of listing $id")
    }

    private fun forget(id: String) {
        kept.edit().remove(id).commit()
    }
}
