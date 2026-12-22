package com.crystallistings.app.money

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.media.ExifInterface
import com.crystallistings.app.editor.oriented
import com.crystallistings.domain.Jpeg
import com.crystallistings.domain.Orientation
import java.io.ByteArrayOutputStream
import java.io.File

/** The longest side, in pixels, a receipt turned into a JPEG is kept to, so the report stays small enough to send. */
private const val MAX_SIDE = 2000
private const val QUALITY = 85

/**
 * The receipt in [file] as a JPEG for the year-end PDF: an upright JPEG as it is; any other image Android can read
 * (PNG, WebP, HEIF, or a photo its EXIF says to turn) turned upright, drawn on white, scaled down to at most [MAX_SIDE]
 * pixels a side, and saved as one, since a PDF never reads EXIF. Null if it isn't an image.
 */
fun receiptJpeg(file: File): Jpeg? {
    val bytes = file.readBytes()
    val orientation = runCatching {
        Orientation.fromExif(ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL))
    }.getOrDefault(Orientation.Upright)
    if (orientation == Orientation.Upright) Jpeg.of(bytes)?.let { return it }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    // Decoded at a power-of-two fraction first, so a huge image never has to fit in memory whole.
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?.oriented(orientation) ?: return null
    val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
    val width = (decoded.width * scale).toInt().coerceAtLeast(1)
    val height = (decoded.height * scale).toInt().coerceAtLeast(1)
    // JPEG has no transparency: what was see-through is white, as on paper, not black.
    val flat = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(flat).apply {
        drawColor(Color.WHITE)
        drawBitmap(Bitmap.createScaledBitmap(decoded, width, height, true), 0f, 0f, null)
    }
    val out = ByteArrayOutputStream()
    flat.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
    return Jpeg.of(out.toByteArray())
}
