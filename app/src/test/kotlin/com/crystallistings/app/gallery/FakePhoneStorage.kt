package com.crystallistings.app.gallery

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import org.robolectric.Robolectric
import java.io.File
import java.io.FileNotFoundException

/**
 * Android's documents provider for the phone's own storage, as far as the gallery uses it: documents are files on the
 * simulated phone's shared storage, called by their path. As the real one does, it numbers a new or renamed file
 * rather than overwrite another, and throws for what isn't there. Where the real one deletes a folder with everything
 * in it, this one refuses, as the gallery must only ever delete an empty one.
 * [failWritesFrom] and [failRenames] stand in for a full phone, [failDeletes] for a file that can't be deleted,
 * [denied] for access she has taken away in Android's settings.
 */
class FakePhoneStorage : DocumentsProvider() {
    /** The file numbered this (the first written is 1), and any later one, finds no space left to be written in. */
    var failWritesFrom = Int.MAX_VALUE
    var failRenames = false
    var failDeletes = false
    var denied = false
    private var writes = 0

    /** Looked at while files are being written: what other apps could see at that moment. */
    var onWrite: () -> Unit = {}

    private val storage get() = Environment.getExternalStorageDirectory()

    private fun file(id: String): File {
        if (denied) throw SecurityException("No access to $id")
        val file = File(storage, id.removePrefix("primary:"))
        if (!file.exists()) throw FileNotFoundException("Missing file for $id")
        return file
    }

    private fun idOf(file: File) = "primary:" + file.relativeTo(storage).path

    private fun unused(folder: File, name: String): File {
        val stem = name.substringBeforeLast('.')
        val ending = name.removePrefix(stem)
        return (sequenceOf(name) + generateSequence(1) { it + 1 }.map { "$stem ($it)$ending" })
            .map { File(folder, it) }.first { !it.exists() }
    }

    override fun onCreate() = true
    override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(arrayOf("root_id"))

    override fun isChildDocument(parent: String, id: String) =
        try {
            file(id).startsWith(file(parent))
        } catch (e: FileNotFoundException) {
            throw IllegalArgumentException("Failed to determine if $id is child of $parent", e)
        }

    override fun queryDocument(id: String, projection: Array<String>?): Cursor = rows(listOf(file(id)))

    override fun queryChildDocuments(id: String, projection: Array<String>?, sort: String?): Cursor =
        rows(file(id).listFiles().orEmpty().toList())

    private fun rows(files: List<File>) =
        MatrixCursor(arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME)).apply {
            files.forEach { addRow(arrayOf(idOf(it), it.name)) }
        }

    override fun createDocument(parent: String, type: String, name: String): String {
        val folder = file(parent)
        require(folder.isDirectory) { "Parent document isn't a directory" }
        val made = unused(folder, name)
        check(if (type == Document.MIME_TYPE_DIR) made.mkdir() else made.createNewFile()) { "Failed to create $made" }
        return idOf(made)
    }

    override fun renameDocument(id: String, name: String): String {
        val before = file(id)
        // The first goes through, so what is already showing has to be taken back.
        if (failRenames && before.parentFile!!.list()!!.any { !it.startsWith(".") }) error("Failed to rename to $name")
        val after = unused(before.parentFile!!, name)
        check(before.renameTo(after)) { "Failed to rename to $after" }
        return idOf(after)
    }

    override fun deleteDocument(id: String) {
        val file = file(id)
        check(!failDeletes && file.delete()) { "Failed to delete $file" }
    }

    override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        onWrite()
        // Linux's always-full device: it opens, then every write to it fails for want of space.
        if (++writes >= failWritesFrom) return ParcelFileDescriptor.open(File("/dev/full"), ParcelFileDescriptor.MODE_WRITE_ONLY)
        return ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.parseMode(mode))
    }

    companion object {
        const val AUTHORITY = "com.android.externalstorage.documents"

        /** Stands in for the phone's own storage in Android's folder picker from now on in this test. */
        fun install(): FakePhoneStorage {
            val info = ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = "android.permission.MANAGE_DOCUMENTS"
                writePermission = "android.permission.MANAGE_DOCUMENTS"
            }
            return Robolectric.buildContentProvider(FakePhoneStorage::class.java).create(info).get()
        }

        /** What the picker gives for the folder at [path] on the phone's own storage. */
        fun tree(path: String): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "primary:$path")
    }
}
