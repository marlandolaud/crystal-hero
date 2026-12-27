package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.crystallistings.domain.Box
import com.crystallistings.domain.CropEdit
import com.crystallistings.domain.Orientation
import com.crystallistings.domain.Size
import com.crystallistings.domain.isVideo
import com.crystallistings.domain.through
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

/** Previews are decoded no bigger than this on their longer side (a power-of-two step down from the file). */
private const val PREVIEW_SIDE = 2048

/** Saved photos are JPEGs at this quality: CameraX's own for a photo. */
private const val JPEG_QUALITY = 95

private const val QUARTER_TURN = 90f

/** Thumbnails, kept once a listing's full-size files leave the phone, are no bigger than this on their longer side. */
private const val THUMBNAIL_SIDE = 512

/** Thumbnails are JPEGs at this quality: small, and only ever shown small. */
private const val THUMBNAIL_QUALITY = 85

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
 * What she has zoomed in on: [part] of the photo as she sees it, turned and mirrored by [orientation], drawn at [scale]
 * screen pixels per photo pixel.
 */
data class DetailView(val orientation: Orientation, val part: Box, val scale: Double)

/** [part] of a photo as she sees it, sharp enough to zoom in on. */
class PhotoDetail(val part: Box, val bitmap: Bitmap) {
    internal val image: ImageBitmap = bitmap.asImageBitmap()
}

/**
 * Reads the part of the photo [file] that [view] shows, out to whole pixels, from the file itself. Only that part is
 * decoded, and to no more than twice as many pixels as it fills on screen, so however big the photo is it takes little
 * memory. Throws [IOException] if it can't be read.
 */
fun readDetail(file: File, view: DetailView): PhotoDetail {
    @Suppress("DEPRECATION") // Its replacement needs Android 12.
    val decoder = BitmapRegionDecoder.newInstance(file.path, false) ?: throw IOException("Couldn't read ${file.name}")
    try {
        val whole = Size(decoder.width, decoder.height)
        val inFile = view.part.through(view.orientation.inverse(), view.orientation.size(whole.width, whole.height))
        val source = Rect(
            floor(inFile.left).toInt(),
            floor(inFile.top).toInt(),
            ceil(inFile.right).toInt(),
            ceil(inFile.bottom).toInt(),
        )
        var sample = 1
        while (2 * (sample * view.scale).pow(2) < 1) sample *= 2
        val cut = decoder.decodeRegion(source, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Couldn't read ${file.name}")
        val read = Box(source.left.toDouble(), source.top.toDouble(), source.right.toDouble(), source.bottom.toDouble())
        val shown = cut.oriented(view.orientation)
        if (shown !== cut) cut.recycle()
        return PhotoDetail(read.through(view.orientation, whole), shown)
    } finally {
        decoder.recycle()
    }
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

/**
 * Writes a thumbnail of the photo or video [file] into [into]: a JPEG no bigger than [maxSide] on its longer side,
 * upright, of the photo or of the video's first frame. Throws [IOException] if [file] can't be read.
 */
fun writeThumbnail(file: File, into: File, maxSide: Int = THUMBNAIL_SIDE) {
    val small = if (isVideo(file.name)) {
        videoFrame(file).scaledToFit(maxSide)
    } else {
        readPhoto(file, maxSide).let { it.preview(it.edit) }
    }
    into.outputStream().use { out ->
        if (!small.compress(Bitmap.CompressFormat.JPEG, THUMBNAIL_QUALITY, out)) throw IOException("Couldn't write ${into.name}")
    }
}

/** The video [file]'s first frame. */
private fun videoFrame(file: File): Bitmap {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.path)
        retriever.getFrameAtTime(0)
    } catch (e: RuntimeException) {
        throw IOException("Couldn't read ${file.name}", e)
    } finally {
        retriever.release()
    } ?: throw IOException("No frame in ${file.name}")
}

/** This bitmap, shrunk to no more than [maxSide] on its longer side if it is bigger. */
private fun Bitmap.scaledToFit(maxSide: Int): Bitmap {
    val longer = maxOf(width, height)
    if (longer <= maxSide) return this
    return Bitmap.createScaledBitmap(this, width * maxSide / longer, height * maxSide / longer, true)
}

/** This bitmap turned and mirrored by [orientation]. */
internal fun Bitmap.oriented(orientation: Orientation): Bitmap =
    Bitmap.createBitmap(this, 0, 0, width, height, orientation.matrix(), true)

/** Mirrors first, then turns clockwise, as [Orientation] does. */
private fun Orientation.matrix() = Matrix().apply {
    if (mirrored) postScale(-1f, 1f)
    postRotate(QUARTER_TURN * quarterTurns)
}
