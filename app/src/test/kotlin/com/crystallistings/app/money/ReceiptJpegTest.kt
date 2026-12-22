package com.crystallistings.app.money

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** A receipt image made ready for the year-end PDF, which can only hold JPEGs. Real image codecs, on the JVM. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReceiptJpegTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun file(name: String, bytes: ByteArray) = File(context.cacheDir, name).apply { writeBytes(bytes) }

    private fun encoded(format: Bitmap.CompressFormat, width: Int = 60, height: Int = 40, colour: Int = Color.RED): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
        return ByteArrayOutputStream().also { bitmap.compress(format, 100, it) }.toByteArray()
    }

    @Test
    fun aJpegIsUsedAsItIs() {
        val bytes = encoded(Bitmap.CompressFormat.JPEG)

        assertArrayEquals(bytes, receiptJpeg(file("receipt.jpg", bytes))!!.bytes)
    }

    @Test
    fun aPngIsTurnedIntoAJpegTheSameSize() {
        val jpeg = receiptJpeg(file("receipt.png", encoded(Bitmap.CompressFormat.PNG, 60, 40)))!!

        assertEquals(60 to 40, jpeg.width to jpeg.height)
        val decoded = BitmapFactory.decodeByteArray(jpeg.bytes, 0, jpeg.bytes.size)
        assertEquals(60, decoded.width)
    }

    @Test
    fun aTransparentPngComesOutOnWhiteNotBlack() {
        val jpeg = receiptJpeg(file("receipt.png", encoded(Bitmap.CompressFormat.PNG, colour = Color.TRANSPARENT)))!!

        val pixel = BitmapFactory.decodeByteArray(jpeg.bytes, 0, jpeg.bytes.size).getPixel(30, 20)
        assert(Color.red(pixel) > 240 && Color.green(pixel) > 240 && Color.blue(pixel) > 240) { Integer.toHexString(pixel) }
    }

    @Test
    fun aHugeImageIsScaledDownToKeepTheReportSmall() {
        val jpeg = receiptJpeg(file("receipt.png", encoded(Bitmap.CompressFormat.PNG, 4000, 1000)))!!

        assertEquals(2000 to 500, jpeg.width to jpeg.height)
    }

    @Test
    fun aPhotoTheCameraMarkedAsTurnedIsTurnedUpright() {
        val photo = file("receipt.jpg", encoded(Bitmap.CompressFormat.JPEG, 60, 40))
        ExifInterface(photo.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val jpeg = receiptJpeg(photo)!!

        assertEquals(40 to 60, jpeg.width to jpeg.height)
    }

    @Test
    fun aJpegMarkedUprightIsStillUsedAsItIs() {
        val photo = file("receipt.jpg", encoded(Bitmap.CompressFormat.JPEG))
        ExifInterface(photo.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            saveAttributes()
        }

        assertArrayEquals(photo.readBytes(), receiptJpeg(photo)!!.bytes)
    }

    @Test
    fun anythingThatIsntAnImageIsNone() {
        assertNull(receiptJpeg(file("receipt.heic", "not an image".encodeToByteArray())))
    }
}
