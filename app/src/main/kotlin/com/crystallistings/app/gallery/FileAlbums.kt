package com.crystallistings.app.gallery

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import com.crystallistings.domain.isVideo
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Albums in [directory] (e.g. Pictures) on Android 8 and 9: files the app writes to shared storage itself, once she
 * allows it, and then tells MediaStore about.
 */
@Suppress("DEPRECATION")
internal class FileAlbums(context: Context, private val directory: String) : Albums {
    private val resolver = context.contentResolver

    private fun folder(name: String) = File(Environment.getExternalStoragePublicDirectory(directory), name)
    private fun folderOf(album: Album) = folder(album.folder)
    private fun copiesOf(album: Album) = album.names.map { File(folderOf(album), it) }

    /** What [copy] is written as until every one is whole: a hidden name, which galleries pass over. */
    private fun hidden(copy: File) = File(copy.parentFile, ".copying-${copy.name}")

    /** A folder with something in it: here a copy could land on a picture of hers with the same name. */
    override fun taken(folder: String): Boolean = folder(folder).list().orEmpty().any { !it.startsWith(".") }

    override fun has(album: Album): Boolean = copiesOf(album).any { it.exists() }

    override fun write(album: Album, files: List<File>) {
        folderOf(album).mkdirs()
        val copies = copiesOf(album)
        try {
            files.zip(copies).forEach { (file, copy) -> file.copyTo(hidden(copy), overwrite = true) }
            copies.forEach { Files.move(hidden(it).toPath(), it.toPath()) }
            val now = System.currentTimeMillis()
            // A second apart, photo 1 newest: many pickers show the newest first.
            copies.forEachIndexed { i, copy -> tellGallery(copy, now - i * MILLIS_PER_SECOND) }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            delete(album)
            throw e
        }
    }

    private fun tellGallery(copy: File, at: Long) {
        copy.setLastModified(at)
        val collection =
            if (isVideo(copy.name)) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaColumns.DATA, copy.path)
            put(MediaColumns.DISPLAY_NAME, copy.name)
            put(MediaColumns.MIME_TYPE, mimeType(copy.name))
            put(MediaColumns.SIZE, copy.length())
            put(MediaColumns.DATE_ADDED, at / MILLIS_PER_SECOND)
            put(MediaColumns.DATE_MODIFIED, at / MILLIS_PER_SECOND)
            put(MediaStore.Images.ImageColumns.DATE_TAKEN, at)
        }
        resolver.insert(collection, values) ?: throw IOException("Couldn't add ${copy.name} to the gallery")
    }

    override fun delete(album: Album) {
        copiesOf(album).forEach { copy ->
            resolver.delete(MediaStore.Files.getContentUri("external"), "${MediaColumns.DATA}=?", arrayOf(copy.path))
            copy.delete()
            hidden(copy).delete()
        }
        // Stays if she has put anything else in it.
        folderOf(album).delete()
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
    }
}
