package com.crystallistings.app.gallery

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import com.crystallistings.domain.GalleryFolderUnusable
import com.crystallistings.domain.folderOnPhone
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val TAG = "PickedAlbums"

/** The folder on the phone that Android's folder picker gave as [tree]. */
internal fun fileOf(tree: Uri): File = fileAt(checkNotNull(folderOnPhone(DocumentsContract.getTreeDocumentId(tree))) { "Not on the phone: $tree" })

/** The file or folder at [path] in the phone's own storage. */
@Suppress("DEPRECATION")
internal fun fileAt(path: String) = File(Environment.getExternalStorageDirectory(), path)

/**
 * Albums in the folder she picked, [tree], on any Android version: written through Android's documents provider, which
 * she has given the app access to there. Whether a file is there is asked of the phone's storage itself, which
 * answers even once that access is gone.
 */
internal class PickedAlbums(
    context: Context,
    private val tree: Uri,
    private val tellGalleries: (List<File>) -> Unit,
) : Albums {
    private val resolver = context.contentResolver
    private val picked = fileOf(tree)

    private fun fileIn(album: Album, name: String) = File(File(picked, album.folder), name)

    /** The document at [path] inside the picked folder; the folder itself if blank. */
    private fun document(path: String = ""): Uri {
        val top = DocumentsContract.getTreeDocumentId(tree)
        val between = if (path.isEmpty() || top.endsWith(":")) "" else "/"
        return DocumentsContract.buildDocumentUriUsingTree(tree, top + between + path)
    }

    /** What [name] is written as until every copy is whole: a hidden name, which galleries pass over. */
    private fun hidden(name: String) = ".copying-$name"

    override fun taken(folder: String): Boolean = File(picked, folder).exists()

    override fun has(album: Album): Boolean = album.names.any { fileIn(album, it).exists() }

    override fun write(album: Album, files: List<File>) {
        makeFolder(album)
        // Last first, so photo 1 is the newest: many pickers show the newest first.
        val lastFirst = album.names.zip(files).asReversed()
        try {
            lastFirst.forEach { (name, file) ->
                val copy = make(album.folder, mimeType(name), hidden(name))
                val out = resolver.openOutputStream(copy) ?: throw IOException("Couldn't write $name")
                out.use { into -> file.inputStream().use { it.copyTo(into) } }
            }
            lastFirst.forEach { (name, _) ->
                DocumentsContract.renameDocument(resolver, document("${album.folder}/${hidden(name)}"), name)
                if (!fileIn(album, name).exists()) throw IOException("Couldn't show $name in the gallery")
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            delete(album)
            throw e
        }
        tellGalleries(lastFirst.map { (name, _) -> fileIn(album, name) })
    }

    /** Makes [album]'s folder: the first thing written, so where a folder that is gone or not hers to use shows. */
    private fun makeFolder(album: Album) {
        try {
            make("", Document.MIME_TYPE_DIR, album.folder)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            throw GalleryFolderUnusable(e)
        }
    }

    /** A new document called [name] in [folder], a path inside the picked folder. */
    private fun make(folder: String, type: String, name: String): Uri =
        DocumentsContract.createDocument(resolver, document(folder), type, name) ?: throw IOException("Couldn't make $name")

    override fun delete(album: Album) {
        album.names.flatMap { listOf(it, hidden(it)) }.filter { fileIn(album, it).exists() }.forEach { delete("${album.folder}/$it") }
        // Stays if she has put anything else in it: deleting a folder would take that with it.
        if (isEmpty(album.folder)) delete(album.folder)
    }

    /** Deletes the document at [path] if it can; what it couldn't is still there for [has] to find. */
    private fun delete(path: String) {
        orNull("delete $path") { DocumentsContract.deleteDocument(resolver, document(path)) }
    }

    /** Whether [folder] is there with nothing in it, as far as can be told. */
    private fun isEmpty(folder: String): Boolean = taken(folder) && orNull("look in $folder") {
        val inside = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(document(folder)))
        resolver.query(inside, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null)?.use { it.count == 0 }
    } ?: false

    /** What [work] gives, or null if it fails: the provider throws all sorts for what is gone or not allowed. */
    private fun <T> orNull(what: String, work: () -> T): T? = try {
        work()
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        Log.w(TAG, "Couldn't $what", e)
        null
    }
}

private const val LONGEST_SCAN_SECONDS = 15L

/** Has Android add [files] to its MediaStore, in this order, and waits until they show in galleries. */
internal fun scan(context: Context, files: List<File>) {
    files.forEach { file ->
        val added = CountDownLatch(1)
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mimeType(file.name))) { _, _ -> added.countDown() }
        // The copies are whole either way; Android gets round to one it is slow over by itself.
        if (!added.await(LONGEST_SCAN_SECONDS, TimeUnit.SECONDS)) Log.w(TAG, "$file is slow to show in the gallery")
    }
}
