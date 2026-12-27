package com.crystallistings.app

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.editor.RegionDecoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Integration: zooming in the crop editor through the real app, folders and image decoding. The fake camera's photo is
 * 4200×2100, all upright lines 2 pixels wide, black and white: too fine for the preview, which shows them as grey.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [RegionDecoder::class])
class EditorZoomFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    private val jpeg: ByteArray = run {
        val bitmap = Bitmap.createBitmap(4200, 2100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val black = Paint().apply { color = Color.BLACK }
        for (x in 0 until 4200 step 4) canvas.drawRect(x.toFloat(), 0f, x + 2f, 2100f, black)
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    @Before
    fun useFakeCamera() {
        app.cameraFactory = { FakeCamera(bytes = jpeg) }
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun waitForText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForDescription(description: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openCamera() {
        waitForText("New listing")
        compose.onNodeWithText("New listing").performClick()
        waitForText("Title")
        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
    }

    private fun takePhoto(title: String) {
        waitForDescription("Take photo")
        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForText(title)
        waitForDescription("Photo being edited")
    }

    private fun photo(name: String) = File(app.filesDir, "Crystals").walk().single { it.name == name }

    private fun shown() = compose.onNodeWithContentDescription("Photo being edited").fetchSemanticsNode()

    private fun pinchFiveTimes() {
        val centre = shown().boundsInRoot.center
        val fitted = shown().size.width
        compose.onRoot().performTouchInput {
            down(0, centre - Offset(20f, 0f))
            down(1, centre + Offset(20f, 0f))
            repeat(10) {
                updatePointerBy(0, Offset(-20f, 0f))
                updatePointerBy(1, Offset(20f, 0f))
                move()
            }
            up(0)
            up(1)
        }
        compose.waitForIdle()
        assertTrue(shown().size.width > fitted * 4.9)
    }

    /** Whether black and white lines can be told apart in the middle of what is on screen. */
    private fun showsLines(): Boolean {
        val view = compose.activity.window.decorView
        val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(screen)) }
        val y = shown().boundsInRoot.center.y.toInt() + 15
        val row = (view.width / 2 + 10 until view.width / 2 + 40).map { Color.red(screen.getPixel(it, y)) }
        return row.max() - row.min() > 120
    }

    @Test
    fun zoomingInShowsTheFilesOwnDetail() {
        openCamera()
        takePhoto("Photo 1 of 1")
        assertFalse(showsLines())

        pinchFiveTimes()

        compose.waitUntil(10_000) { showsLines() }
    }

    @Test
    fun ifTheDetailCantBeReadThePreviewStays() {
        openCamera()
        takePhoto("Photo 1 of 1")
        photo("01.jpg").writeText("not a photo any more")

        pinchFiveTimes()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        assertFalse(showsLines())
        compose.onNodeWithText("Keep as is").performClick()
        waitForText("Saving to this listing · 1 photo")
    }

    @Test
    fun ifThereIsNoMemoryForTheDetailThePreviewStays() {
        openCamera()
        takePhoto("Photo 1 of 1")
        RegionDecoder.outOfMemory = true
        try {
            pinchFiveTimes()
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()

            assertFalse(showsLines())
            compose.onNodeWithText("Keep as is").performClick()
            waitForText("Saving to this listing · 1 photo")
        } finally {
            RegionDecoder.outOfMemory = false
        }
    }

    @Test
    fun saveAfterOnlyZoomingLeavesTheFileByteForByte() {
        openCamera()
        takePhoto("Photo 1 of 1")
        val file = photo("01.jpg")
        assertTrue(file.setLastModified(1_000_000L))

        pinchFiveTimes()
        compose.onNodeWithText("Save").performClick()

        waitForText("Saving to this listing · 1 photo")
        assertArrayEquals(jpeg, file.readBytes())
        assertTrue("never written", file.lastModified() == 1_000_000L)
    }

    @Test
    fun theSameCropSavedZoomedAndFittedGivesTheSameImage() {
        openCamera()
        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("4:5").performClick()
        compose.onNodeWithText("Save").performClick()
        waitForText("Saving to this listing · 1 photo")

        takePhoto("Photo 2 of 2")
        compose.onNodeWithText("4:5").performClick()
        pinchFiveTimes()
        compose.onNodeWithText("Save").performClick()
        waitForText("Saving to this listing · 2 photos")

        val fitted = photo("01.jpg").readBytes()
        assertFalse(jpeg.contentEquals(fitted))
        assertArrayEquals(fitted, photo("02.jpg").readBytes())
    }
}
