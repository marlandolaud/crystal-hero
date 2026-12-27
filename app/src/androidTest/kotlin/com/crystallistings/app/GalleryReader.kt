package com.crystallistings.app

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns

/** One of the app's copies, as MediaStore has it: [added] grows with each file added to the phone. */
class GalleryCopy(val folder: String, val name: String, val type: String, val album: String, val added: Long, val bytes: ByteArray)

/** The app's copies in the phone's real gallery, by folder and name, their bytes read back through MediaStore. */
fun galleryCopies(context: Context): List<GalleryCopy> {
    val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val columns = arrayOf(
        MediaColumns._ID, MediaColumns.RELATIVE_PATH, MediaColumns.DISPLAY_NAME, MediaColumns.MIME_TYPE, MediaColumns.BUCKET_DISPLAY_NAME,
    )
    val ours = "${MediaColumns.OWNER_PACKAGE_NAME}=?"
    return context.contentResolver.query(files, columns, ours, arrayOf(context.packageName), null)!!.use { row ->
        generateSequence { if (row.moveToNext()) row else null }.map {
            val bytes = context.contentResolver.openInputStream(ContentUris.withAppendedId(files, it.getLong(0)))!!.use { s -> s.readBytes() }
            GalleryCopy(it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getLong(0), bytes)
        }.toList()
    }.sortedBy { it.folder + it.name }
}

/** Deletes every copy the app has put in the gallery, and forgets whose they were. */
fun clearGallery(context: Context) {
    val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    context.contentResolver.delete(files, "${MediaColumns.OWNER_PACKAGE_NAME}=?", arrayOf(context.packageName))
    context.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit().clear().commit()
}
