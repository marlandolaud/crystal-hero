package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.crystallistings.domain.CropEdit
import com.crystallistings.domain.Orientation
import java.io.File
import java.io.IOException

/** Previews are decoded no bigger than this on their longer side (a power-of-two step down from the file). */
private const val PREVIEW_SIDE = 2048

/** Saved photos are JPEGs at this quality: CameraX's own for a photo. */
private const val JPEG_QUALITY = 95

private const val QUARTER_TURN = 90f

/** A photo open in the editor: its [edit], to start with upright as its EXIF says, and a small copy to show. */
class EditorPhoto internal constructor(val edit: CropEdit, private val small: Bitmap) {
    /** The photo as she sees it with [edit]: turned and mirrored (the crop box is drawn over it, not cut). */
    fun preview(edit: CropEdit): Bitmap = small.oriented(edit.orientation)
}

/**
 * Reads the photo [file] for the editor: its size and EXIF orientation, and a copy no bigger than
 * [maxPreviewSide] to show. Throws [IOException] if it isn't an image Android can read.
 */
fun readPhoto(file: File, maxPreviewSide: Int = PREVIEW_SIDE): EditorPhoto {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("${file.name} isn't an image")
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPreviewSide) sample *= 2
    val small = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: throw IOException("Couldn't read ${file.name}")
    val exif = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    return EditorPhoto(CropEdit.of(bounds.outWidth, bounds.outHeight, Orientation.fromExif(exif)), small)
}

/**
 * Writes the photo [file] with [edit] applied into [into], as a JPEG with its pixels upright: the crop box is cut
 * from [file]'s pixels, then turned and mirrored. The result has no EXIF, so nothing turns it again.
 */
fun writeEdit(file: File, edit: CropEdit, into: File) {
    val cut = edit.cut()
    val whole = BitmapFactory.decodeFile(file.path) ?: throw IOException("Couldn't read ${file.name}")
    val box = cut.source
    val result = Bitmap.createBitmap(whole, box.left, box.top, box.right - box.left, box.bottom - box.top, cut.orientation.matrix(), true)
    // A full-size photo is tens of megabytes: let it go before the result is encoded.
    if (result !== whole) whole.recycle()
    into.outputStream().use { out ->
        if (!result.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) throw IOException("Couldn't write ${into.name}")
    }
}

/** This bitmap turned and mirrored by [orientation]. */
private fun Bitmap.oriented(orientation: Orientation): Bitmap =
    Bitmap.createBitmap(this, 0, 0, width, height, orientation.matrix(), true)

/** Mirrors first, then turns clockwise, as [Orientation] does. */
private fun Orientation.matrix() = Matrix().apply {
    if (mirrored) postScale(-1f, 1f)
    postRotate(QUARTER_TURN * quarterTurns)
}
