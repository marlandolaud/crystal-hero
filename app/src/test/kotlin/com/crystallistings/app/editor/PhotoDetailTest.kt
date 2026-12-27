package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Box
import com.crystallistings.domain.CropEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException

/**
 * Integration: the part of a photo she has zoomed in on, read from a real JPEG. [RegionDecoder] stands in
 * for Android's decoder, which PhotoDetailDeviceTest uses. The photo is 320×160, previewed at 80×40. Each of its
 * quarters is another colour, crossed by dark lines 4 pixels wide and 4 apart: the file shows them, and the preview is
 * too small to.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [RegionDecoder::class])
class PhotoDetailTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun striped(exif: Int): File {
        val bitmap = Bitmap.createBitmap(320, 160, Bitmap.Config.ARGB_8888)
        for (y in 0 until 160) for (x in 0 until 320) {
            val quarter = when {
                y < 80 -> if (x < 160) Color.RED else Color.GREEN
                else -> if (x < 160) Color.BLUE else Color.YELLOW
            }
            // Slanted, so they cross every row and column whichever way the photo is turned.
            bitmap.setPixel(x, y, if ((x + y) / 4 % 2 == 0) quarter else Color.BLACK)
        }
        val file = folder.newFile("$exif.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, "$exif")
            saveAttributes()
        }
        return file
    }

    private fun pixels(bitmap: Bitmap) =
        (0 until bitmap.height).flatMap { y -> (0 until bitmap.width).map { x -> bitmap.getPixel(x, y) } }

    private fun brightest(pixel: Int) = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))

    /** The one colour of a bitmap from inside one quarter, whatever its lines do to its brightness. */
    private fun colourOf(bitmap: Bitmap): String {
        val all = pixels(bitmap)
        val half = all.maxOf { brightest(it) } / 2
        val (r, g, b) = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).map { part -> all.maxOf(part) > half }
        return when {
            r && g -> "yellow"
            r -> "red"
            g -> "green"
            b -> "blue"
            else -> "none"
        }
    }

    /** Whether the dark lines can be told from the colour between them. */
    private fun showsLines(bitmap: Bitmap) = pixels(bitmap).map(::brightest).let { it.max() - it.min() > 150 }

    /** A 40×40 box well inside each quarter of [edit], as she sees it. */
    private fun quarters(edit: CropEdit): List<Box> = listOf(1, 3).flatMap { down ->
        listOf(1, 3).map { across ->
            val x = edit.shown.width * across / 4.0
            val y = edit.shown.height * down / 4.0
            Box(x - 20, y - 20, x + 20, y + 20)
        }
    }

    /** The same part of [edit]'s small preview. */
    private fun previewed(photo: EditorPhoto, edit: CropEdit, part: Box): Bitmap {
        val preview = photo.preview(edit)
        val scale = preview.width.toDouble() / edit.shown.width
        return Bitmap.createBitmap(
            preview,
            (part.left * scale).toInt(), (part.top * scale).toInt(),
            (part.width * scale).toInt(), (part.height * scale).toInt(),
        )
    }

    @Test
    fun detailIsTheFilesOwnTheRightWayUpHoweverThePhotoWasSavedAndTurned() {
        for (exif in 1..8) {
            val file = striped(exif)
            val photo = readPhoto(file, maxPreviewSide = 80)
            val edits = mapOf(
                "as opened" to photo.edit,
                "rotated" to photo.edit.rotated(),
                "flipped" to photo.edit.flipped(),
                "rotated and flipped" to photo.edit.rotated().flipped(),
            )
            for ((how, edit) in edits) for (part in quarters(edit)) {
                val name = "EXIF $exif, $how, $part"
                val detail = readDetail(file, DetailView(edit.orientation, part, scale = 1.0))
                val preview = previewed(photo, edit, part)

                assertEquals(name, part, detail.part)
                assertEquals(name, listOf(40, 40), listOf(detail.bitmap.width, detail.bitmap.height))
                assertEquals(name, colourOf(preview), colourOf(detail.bitmap))
                assertTrue("$name: detail shows the lines", showsLines(detail.bitmap))
                assertTrue("$name: preview is too small to", !showsLines(preview))
            }
        }
    }

    @Test
    fun detailNeverHasMoreThanTwiceTheScreensPixels() {
        val file = striped(exif = 1)
        val orientation = readPhoto(file).edit.orientation
        fun widthAt(scale: Double) =
            readDetail(file, DetailView(orientation, Box(0.0, 0.0, 160.0, 80.0), scale)).bitmap.width

        assertEquals(160, widthAt(scale = 2.0))
        // 160×80 for 115×58 on screen, but 160×80 for 112×56 would be more than twice as many.
        assertEquals(160, widthAt(scale = 0.72))
        assertEquals(80, widthAt(scale = 0.7))
        assertEquals(80, widthAt(scale = 0.5))
        assertEquals(40, widthAt(scale = 0.2))
    }

    @Test
    fun aPartBetweenPixelsIsReadOutToWholeOnesOnThePhoto() {
        val file = striped(exif = 6)
        val edit = readPhoto(file).edit // 160×320 as she sees it

        val detail = readDetail(file, DetailView(edit.orientation, Box(10.4, 20.6, 159.7, 319.2), scale = 1.0))

        assertEquals(Box(10.0, 20.0, 160.0, 320.0), detail.part)
        assertEquals(listOf(150, 300), listOf(detail.bitmap.width, detail.bitmap.height))
    }

    @Test
    fun aFileThatIsntAnImageHasNoDetail() {
        val file = folder.newFile("01.jpg").apply { writeText("not a photo") }
        val orientation = CropEdit.of(80, 40).orientation

        assertThrows(IOException::class.java) {
            readDetail(file, DetailView(orientation, Box(0.0, 0.0, 10.0, 10.0), scale = 1.0))
        }
    }
}
