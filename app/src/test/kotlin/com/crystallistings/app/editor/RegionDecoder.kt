package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.io.IOException

/**
 * Robolectric's own BitmapRegionDecoder gives blank bitmaps. This one decodes the file for real and cuts the region
 * out of it. PhotoDetailDeviceTest checks Android's.
 */
@Implements(BitmapRegionDecoder::class)
class RegionDecoder {
    private lateinit var whole: Bitmap

    @Implementation
    fun getWidth() = whole.width

    @Implementation
    fun getHeight() = whole.height

    @Implementation
    fun decodeRegion(region: Rect, options: BitmapFactory.Options): Bitmap {
        if (outOfMemory) throw OutOfMemoryError("as a test asked")
        val cut = Bitmap.createBitmap(whole, region.left, region.top, region.width(), region.height())
        val sample = options.inSampleSize
        return Bitmap.createScaledBitmap(cut, cut.width / sample, cut.height / sample, true)
    }

    @Implementation
    fun recycle() = Unit

    companion object {
        /** Whether decoding runs out of memory. A test that sets it puts it back. */
        var outOfMemory = false

        @JvmStatic
        @Implementation
        fun newInstance(path: String, @Suppress("UNUSED_PARAMETER") shareable: Boolean): BitmapRegionDecoder {
            val whole = BitmapFactory.decodeFile(path) ?: throw IOException("Image format not supported")
            val decoder = Shadow.newInstanceOf(BitmapRegionDecoder::class.java)
            Shadow.extract<RegionDecoder>(decoder).whole = whole
            return decoder
        }
    }
}
