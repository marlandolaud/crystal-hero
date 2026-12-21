package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.AspectPreset
import com.crystallistings.domain.Corner
import com.crystallistings.domain.Orientation
import com.crystallistings.domain.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Integration: real JPEGs read into the editor and saved from it, with Android's own image decoding. Each test
 * photo is 80×40 pixels in four coloured quarters, so where a colour ends up says how it was turned or cut.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var made = 0

    /** An 80×40 JPEG: red top-left, green top-right, blue bottom-left, yellow bottom-right. */
    private fun quarters(exif: Int? = null): File {
        val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        fun fill(color: Int, left: Int, top: Int) {
            paint.color = color
            canvas.drawRect(left.toFloat(), top.toFloat(), left + 40f, top + 20f, paint)
        }
        fill(Color.RED, 0, 0)
        fill(Color.GREEN, 40, 0)
        fill(Color.BLUE, 0, 20)
        fill(Color.YELLOW, 40, 20)
        val file = folder.newFile("%02d.jpg".format(++made))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        if (exif != null) {
            ExifInterface(file.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, "$exif")
                saveAttributes()
            }
        }
        return file
    }

    private fun decode(file: File): Bitmap = BitmapFactory.decodeFile(file.path)

    /** The colour near ([x], [y]), as one of the four, or the pixel itself if it is none of them. */
    private fun Bitmap.colourAt(x: Int, y: Int): String {
        val pixel = getPixel(x, y)
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        return when {
            r > 200 && g > 200 && b < 60 -> "yellow"
            r > 200 && g < 60 && b < 60 -> "red"
            r < 60 && g > 200 && b < 60 -> "green"
            r < 60 && g < 60 && b > 200 -> "blue"
            else -> "#%06x".format(pixel and 0xFFFFFF)
        }
    }

    /** The colours in the four corners of the image: top-left, top-right, bottom-left, bottom-right. */
    private fun Bitmap.corners() = listOf(
        colourAt(2, 2),
        colourAt(width - 3, 2),
        colourAt(2, height - 3),
        colourAt(width - 3, height - 3),
    )

    private fun exifOf(file: File) =
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)

    @Test
    fun readsThePhotoUprightAsItsExifSays() {
        assertEquals(Size(80, 40), readPhoto(quarters()).edit.shown)

        val sideways = readPhoto(quarters(exif = ExifInterface.ORIENTATION_ROTATE_90))

        assertEquals(Size(40, 80), sideways.edit.shown)
        assertEquals(Orientation.fromExif(6), sideways.edit.orientation)
        assertFalse(sideways.edit.edited)
    }

    @Test
    fun thePreviewIsShownUprightAndAsEdited() {
        val sideways = readPhoto(quarters(exif = ExifInterface.ORIENTATION_ROTATE_90))
        // Turned clockwise: blue comes to the top-left.
        val preview = sideways.preview(sideways.edit)
        assertEquals(listOf(40, 80), listOf(preview.width, preview.height))
        assertEquals(listOf("blue", "red", "yellow", "green"), preview.corners())

        assertEquals(listOf("red", "blue", "green", "yellow"), sideways.preview(sideways.edit.flipped()).corners())
    }

    @Test
    fun aLargePhotoIsPreviewedSmaller() {
        val photo = readPhoto(quarters(), maxPreviewSide = 40)

        val preview = photo.preview(photo.edit)

        assertTrue("${preview.width}", preview.width <= 40)
        assertEquals(2.0, preview.width.toDouble() / preview.height, 0.01)
        assertEquals(Size(80, 40), photo.edit.shown)
    }

    @Test
    fun savingACropKeepsOnlyTheBox() {
        val file = quarters()
        val photo = readPhoto(file)
        val topLeft = photo.edit.dragCorner(Corner.BottomRight, -40.0, -20.0)

        writeEdit(file, topLeft, file)

        val saved = decode(file)
        assertEquals(listOf(40, 20), listOf(saved.width, saved.height))
        assertEquals(listOf("red", "red", "red", "red"), saved.corners())
    }

    @Test
    fun savingAppliesRotateToThePixels() {
        val file = quarters()
        val photo = readPhoto(file)

        writeEdit(file, photo.edit.rotated(), file)

        val saved = decode(file)
        // A quarter turn anticlockwise: green, top-right, comes to the top-left.
        assertEquals(listOf(40, 80), listOf(saved.width, saved.height))
        assertEquals(listOf("green", "yellow", "red", "blue"), saved.corners())
    }

    @Test
    fun savingAppliesFlipToThePixels() {
        val file = quarters()

        writeEdit(file, readPhoto(file).edit.flipped(), file)

        assertEquals(listOf("green", "red", "yellow", "blue"), decode(file).corners())
    }

    @Test
    fun aPhotoSavedSidewaysIsSavedUprightWithNoExifTurnLeft() {
        val file = quarters(exif = ExifInterface.ORIENTATION_ROTATE_90)
        val photo = readPhoto(file)
        // Upright it is 40×80 with blue top-left; keep its top half, then flip it.
        val edit = photo.edit.dragCorner(Corner.BottomRight, 0.0, -40.0).flipped()

        writeEdit(file, edit, file)

        val saved = decode(file)
        assertEquals(listOf(40, 40), listOf(saved.width, saved.height))
        assertEquals(listOf("red", "blue", "red", "blue"), saved.corners())
        assertTrue(exifOf(file) in listOf(ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL))
        // Read back, it is what she saw, and nothing more to do.
        val reread = readPhoto(file)
        assertEquals(Size(40, 40), reread.edit.shown)
        assertFalse(reread.edit.edited)
    }

    @Test
    fun aPresetCropIsSavedAtItsShape() {
        val file = quarters()

        writeEdit(file, readPhoto(file).edit.withPreset(AspectPreset.Square), file)

        val saved = decode(file)
        assertEquals(listOf(40, 40), listOf(saved.width, saved.height))
        assertEquals(listOf("red", "green", "blue", "yellow"), saved.corners())
    }

    @Test
    fun theEditIsWrittenWhereItIsAsked() {
        val file = quarters()
        val before = file.readBytes()
        val into = folder.newFile(".editing-01.jpg")

        writeEdit(file, readPhoto(file).edit.rotated(), into)

        assertTrue(before.contentEquals(file.readBytes()))
        assertEquals(80, decode(into).height)
    }

    @Test
    fun aThumbnailIsASmallUprightJpegOfThePhoto() {
        val file = quarters(exif = ExifInterface.ORIENTATION_ROTATE_90)
        val into = folder.newFile("thumb.jpg")

        writeThumbnail(file, into, maxSide = 40)

        val thumb = decode(into)
        // Upright it is 40×80 with blue top-left; no bigger than 40 on its longer side.
        assertEquals(listOf(20, 40), listOf(thumb.width, thumb.height))
        assertEquals(listOf("blue", "red", "yellow", "green"), thumb.corners())
        assertTrue(exifOf(into) in listOf(ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL))
    }

    @Test
    fun aThumbnailIsNoBiggerThanItNeedsToBeByDefault() {
        val into = folder.newFile("thumb.jpg")

        writeThumbnail(quarters(), into)

        assertEquals(listOf(80, 40), decode(into).let { listOf(it.width, it.height) })
    }

    @Test(expected = java.io.IOException::class)
    fun aFileThatIsntAnImageHasNoThumbnail() {
        writeThumbnail(folder.newFile("01.jpg").apply { writeText("not a photo") }, folder.newFile("thumb.jpg"))
    }

    @Test(expected = java.io.IOException::class)
    fun aVideoWithNoFrameToReadHasNoThumbnail() {
        writeThumbnail(folder.newFile("02.mp4").apply { writeText("not a video") }, folder.newFile("thumb.jpg"))
    }

    /** A video file whose first frame, as Android reads it, is a [width]×[height] green picture. */
    private fun video(width: Int, height: Int): File {
        val file = folder.newFile("%02d.mp4".format(++made)).apply { writeText("video") }
        val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        org.robolectric.shadows.ShadowMediaMetadataRetriever.addFrame(file.path, 0, frame)
        return file
    }

    @Test
    fun aVideosThumbnailIsItsFirstFrameMadeSmall() {
        val into = folder.newFile("thumb.jpg")

        writeThumbnail(video(100, 50), into, maxSide = 40)

        val thumb = decode(into)
        assertEquals(listOf(40, 20), listOf(thumb.width, thumb.height))
        assertEquals(listOf("green", "green", "green", "green"), thumb.corners())
    }

    @Test
    fun aSmallVideoFrameIsKeptAtItsSize() {
        val into = folder.newFile("thumb.jpg")

        writeThumbnail(video(30, 40), into, maxSide = 40)

        assertEquals(listOf(30, 40), decode(into).let { listOf(it.width, it.height) })
    }
}
