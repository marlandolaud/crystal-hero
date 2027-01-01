package com.crystallistings.app.gallery

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import org.robolectric.Robolectric
import java.io.File

/**
 * Android's MediaStore, as far as the gallery uses it: rows in a database, files on the simulated phone's shared
 * storage. As the real one does, it leaves pending rows out of queries and deletes unless asked for one by its URI,
 * and a row's file goes with it. [failWritesFrom] and [failPublishing] stand in for a full phone, [failDeletes] for
 * a file that can't be deleted.
 */
class FakeMediaStore : ContentProvider() {
    private val db = SQLiteDatabase.create(null).apply {
        execSQL(
            "CREATE TABLE files (_id INTEGER PRIMARY KEY AUTOINCREMENT, _display_name TEXT, mime_type TEXT, " +
                "relative_path TEXT, is_pending INTEGER DEFAULT 0, owner_package_name TEXT, " +
                // Android 8 and 9 only, where the app writes the file itself and says where it is.
                "_data TEXT, _size INTEGER, date_added INTEGER, date_modified INTEGER, datetaken INTEGER)",
        )
    }
    /** The file numbered this (the first written is 1), and any later one, finds no space left to be written in. */
    var failWritesFrom = Int.MAX_VALUE
    var failPublishing = false
    var failDeletes = false
    private var writes = 0

    /** Looked at while files are being written: what other apps could see at that moment. */
    var onWrite: () -> Unit = {}

    /** One file other apps' pickers can see. */
    data class Shown(val id: Long, val path: String, val type: String, val bytes: List<Byte>)

    /** The files other apps can see, in the order of their names. */
    fun shown(): List<Shown> = rows("is_pending=0")

    /** Every file, half-written ones too. */
    fun everything(): List<Shown> = rows("1=1")

    /** The files on Android 8 and 9 the gallery has been told of, newest first. */
    fun told(): List<String> = db.rawQuery("SELECT _data FROM files ORDER BY datetaken DESC", null).use { row ->
        generateSequence { if (row.moveToNext()) row.getString(0) else null }.toList()
    }

    private fun rows(where: String) =
        db.rawQuery("SELECT _id, relative_path, _display_name, mime_type FROM files WHERE $where ORDER BY relative_path, _display_name", null).use { row ->
            generateSequence { if (row.moveToNext()) row else null }.map {
                val path = it.getString(1) + it.getString(2)
                Shown(it.getLong(0), path, it.getString(3), File(storage, path).takeIf(File::exists)?.readBytes()?.toList().orEmpty())
            }.toList()
        }

    /** Another app's image, put in [folder] (Pictures/…/). */
    fun addForeign(folder: String, name: String) = add(folder, name, "com.other")

    /** A copy the app made earlier, in [folder] (DCIM/…/). */
    fun addOwn(folder: String, name: String) = add(folder, name, context!!.packageName)

    private fun add(folder: String, name: String, owner: String) {
        db.insertOrThrow("files", null, ContentValues().apply {
            put("relative_path", folder); put("_display_name", name); put("mime_type", "image/jpeg"); put("owner_package_name", owner)
            put("_data", File(storage, folder + name).path)
        })
        File(storage, folder + name).apply { parentFile!!.mkdirs() }.writeBytes(byteArrayOf(7))
    }

    /** She deletes [shown] in her gallery app. */
    fun deleteInGallery(shown: Shown) {
        db.delete("files", "_id=?", arrayOf(shown.id.toString()))
        File(storage, shown.path).delete()
    }

    private val storage get() = Environment.getExternalStorageDirectory()

    private fun idOf(uri: Uri) = uri.lastPathSegment?.toLongOrNull()

    /** [selection], for one row if [uri] names one, otherwise for every row that isn't pending. */
    private fun where(uri: Uri, selection: String?): String {
        // How MediaStore.setIncludePending asks for files still being written too.
        val pendingToo = uri.getQueryParameter("includePending") == "1"
        val rows = idOf(uri)?.let { "_id=$it" } ?: if (pendingToo) "1=1" else "is_pending=0"
        return if (selection == null) rows else "$rows AND ($selection)"
    }

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor =
        db.query("files", projection, where(uri, selection), args, null, null, sort)

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val row = ContentValues(values).apply { put("owner_package_name", context!!.packageName) }
        return ContentUris.withAppendedId(uri, db.insertOrThrow("files", null, row))
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        // The first goes through, so what is already showing has to be taken back.
        if (failPublishing && shown().isNotEmpty()) return 0
        return db.update("files", values, where(uri, selection), args)
    }

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
        if (failDeletes) return 0
        val where = where(uri, selection)
        db.query("files", arrayOf("relative_path", "_display_name"), where, args, null, null, null).use {
            while (it.moveToNext()) if (!it.isNull(0)) File(storage, it.getString(0) + it.getString(1)).delete()
        }
        return db.delete("files", where, args)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        onWrite()
        // Linux's always-full device: it opens, then every write to it fails for want of space.
        if (++writes >= failWritesFrom) return ParcelFileDescriptor.open(File("/dev/full"), ParcelFileDescriptor.MODE_WRITE_ONLY)
        val path = everything().single { it.id == idOf(uri) }.path
        val file = File(storage, path).apply { parentFile!!.mkdirs() }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode) or ParcelFileDescriptor.MODE_CREATE)
    }

    companion object {
        /** Stands in for the phone's MediaStore from now on in this test. */
        fun install(): FakeMediaStore = Robolectric.setupContentProvider(FakeMediaStore::class.java, "media")
    }
}
