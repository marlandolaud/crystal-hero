package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Box
import com.crystallistings.domain.CropEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * On a device, with Android's own region decoder: the part of a photo she has zoomed in on, read from a real JPEG. The photo
 * is 320×160, previewed at 80×40. Each of its quarters is another colour, crossed by dark lines 4 pixels wide and 4
 * apart: the file shows them, and the preview is too small to. PhotoDetailTest has the rest, on the JVM with a
 * stand-in for the decoder.
 */
@RunWith(AndroidJUnit4::class)
class PhotoDetailDeviceTest {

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
}
