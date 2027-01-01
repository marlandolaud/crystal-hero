package com.crystallistings.app.gallery

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.annotation.RequiresApi
import com.crystallistings.domain.isVideo
import java.io.File
import java.io.IOException

/**
 * Albums on Android 10 and later, where an app may add to the gallery, and delete what it added, without permission.
 * Photos go in the shared folder [photosIn] (e.g. Pictures) and videos in [videosIn], usually the same one.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class ScopedAlbums(
    private val context: Context,
    private val photosIn: String,
    private val videosIn: String,
) : Albums {
    private val resolver = context.contentResolver
    private val everything = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    // The app's own files in the album's folders: anything else in there isn't ours to touch.
    private val ours = "${MediaColumns.RELATIVE_PATH} IN (?,?) AND ${MediaColumns.OWNER_PACKAGE_NAME}=?"
    private fun oursIn(album: Album) = arrayOf(pathIn(photosIn, album), pathIn(videosIn, album), context.packageName)

    private fun pathIn(directory: String, album: Album) = "$directory/${album.folder}/"

    @Suppress("DEPRECATION")
    private fun foldersCalled(name: String) =
        setOf(photosIn, videosIn).map { File(Environment.getExternalStoragePublicDirectory(it), name) }

    /** MediaStore would let copies in among what is there already, hers or another app's. */
    override fun taken(folder: String): Boolean = foldersCalled(folder).any { it.exists() }

    /** Files still being written, or in the trash, aren't counted: MediaStore leaves them out by itself. */
    override fun has(album: Album): Boolean =
        resolver.query(everything, arrayOf(MediaColumns._ID), ours, oursIn(album), null)?.use { it.count > 0 } ?: false

    /** The files of [album] still pending: with no copy under way, those the app was killed while writing. */
    private fun halfWritten(album: Album): List<Uri> {
        // Deprecated, but the one way Android 10 has, and later versions still take it.
        @Suppress("DEPRECATION")
        val pendingToo = MediaStore.setIncludePending(everything)
        val pending = "$ours AND ${MediaColumns.IS_PENDING}=1"
        return resolver.query(pendingToo, arrayOf(MediaColumns._ID), pending, oursIn(album), null)?.use { row ->
            generateSequence { if (row.moveToNext()) ContentUris.withAppendedId(everything, row.getLong(0)) else null }.toList()
        }.orEmpty()
    }

    override fun write(album: Album, files: List<File>) {
        val added = mutableListOf<Uri>()
        try {
            // Last first, so photo 1 is the newest: many pickers show the newest first.
            album.names.zip(files).asReversed().forEach { (name, file) ->
                val copy = add(album, name).also { added += it }
                val out = resolver.openOutputStream(copy) ?: throw IOException("Couldn't write $name")
                out.use { into -> file.inputStream().use { it.copyTo(into) } }
            }
            added.forEach(::show)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            added.forEach { runCatching { resolver.delete(it, null, null) } }
            deleteFoldersIfEmpty(album)
            throw e
        }
    }

    /** A new, empty file called [name], which only this app sees until [show]. */
    private fun add(album: Album, name: String): Uri {
        val video = isVideo(name)
        val collection = if (video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, mimeType(name))
            put(MediaColumns.RELATIVE_PATH, pathIn(if (video) videosIn else photosIn, album))
            put(MediaColumns.IS_PENDING, 1)
        }
        return resolver.insert(collection, values) ?: throw IOException("Couldn't add $name to the gallery")
    }

    private fun show(copy: Uri) {
        val shown = resolver.update(copy, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
        if (shown != 1) throw IOException("Couldn't show $copy in the gallery")
    }

    override fun delete(album: Album) {
        resolver.delete(everything, ours, oursIn(album))
        halfWritten(album).forEach { resolver.delete(it, null, null) }
        deleteFoldersIfEmpty(album)
    }

    private fun deleteFoldersIfEmpty(album: Album) {
        // Only tidying: a folder with anything in it stays, and an empty one that can't go shows nowhere.
        foldersCalled(album.folder).forEach { it.delete() }
    }
}
