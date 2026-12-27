package com.crystallistings.app

import android.Manifest
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.crystallistings.domain.Orientation
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * UI test on a device or emulator, with the real CameraX camera: the editor opens on the photo just taken, a
 * real touch drags a crop handle, and Save writes the cropped, turned photo over the original, upright.
 */
@RunWith(AndroidJUnit4::class)
class EditorDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")

    /** Starts and ends with no listings on the phone, so other device tests see a clean app. */
    private val noListings = object : ExternalResource() {
        override fun before() = clear()
        override fun after() = clear()
        private fun clear() {
            crystals.deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.CAMERA))
        .around(noListings)
        .around(compose)

    private fun waitFor(matcher: SemanticsMatcher, timeoutMillis: Long = 10_000) {
        compose.waitUntil(timeoutMillis) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun photo() = crystals.walk().single { it.name == "01.jpg" }

    private fun sizeOf(file: File): List<Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return listOf(options.outWidth, options.outHeight)
    }

    private fun exifOf(file: File) =
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)

    /** Starts Quartz necklace, takes one photo and waits for the editor on it. */
    private fun takeOnePhoto() {
        compose.onNodeWithText("New listing").performClick()
        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitFor(hasContentDescription("Take photo"))
        compose.onNodeWithContentDescription("Take photo").performClick()
        waitFor(hasText("Photo 1 of 1"), timeoutMillis = 20_000)
        waitFor(hasContentDescription("Photo being edited"))
    }

    @Test
    fun aDraggedCropAndARotateAreSavedOverThePhotoUpright() {
        takeOnePhoto()
        val file = photo()
        val (fileWidth, fileHeight) = sizeOf(file)
        // As she sees it: upright, as the camera's EXIF says.
        val upright = Orientation.fromExif(exifOf(file)).size(fileWidth, fileHeight)
        val shown = compose.onNodeWithContentDescription("Photo being edited").fetchSemanticsNode().size

        // Halve the box's width with the bottom-right handle, by real touch.
        compose.onNodeWithContentDescription("Crop handle, bottom right").performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(-shown.width / 2f / 20, 0f)) }
            up()
        }
        compose.onNodeWithText("Rotate").performClick()
        compose.onNodeWithText("Save").performClick()

        waitFor(hasText("Saving to this listing · 1 photo"), timeoutMillis = 20_000)
        val (savedWidth, savedHeight) = sizeOf(file)
        // Turned a quarter: the halved width is now the height.
        assertTrue("height $savedHeight of ${upright.width}", abs(savedHeight - upright.width / 2.0) < upright.width * 0.03)
        assertTrue("width $savedWidth of ${upright.height}", abs(savedWidth - upright.height) < upright.height * 0.03)
        assertTrue(exifOf(file) in listOf(ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL))
        assertEquals(listOf("01.jpg", "listing.json"), file.parentFile!!.list()!!.sorted())
    }

    @Test
    fun aRealPinchZoomsInAndACornerDragThenSavesTheExpectedSize() {
        takeOnePhoto()
        val file = photo()
        val (fileWidth, fileHeight) = sizeOf(file)
        val upright = Orientation.fromExif(exifOf(file)).size(fileWidth, fileHeight)
        val shownPhoto = compose.onNodeWithContentDescription("Photo being edited")
        val fitted = shownPhoto.fetchSemanticsNode().size
        val corner = compose.onNodeWithContentDescription("Crop handle, bottom right")

        // Around the bottom-right corner, so it stays in view.
        corner.performTouchInput {
            down(0, center - Offset(100f, 0f))
            down(1, center - Offset(60f, 0f))
            repeat(20) {
                updatePointerBy(0, Offset(-4f, 0f))
                move()
            }
            up(0)
            up(1)
        }
        val zoomed = shownPhoto.fetchSemanticsNode().size
        // From 40 apart to 120.
        assertTrue("${fitted.width} to ${zoomed.width}", abs(zoomed.width - fitted.width * 3) < fitted.width * 0.1)

        // A fifth of the zoomed photo's width is a fifth of the crop's, whatever the zoom.
        corner.performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(-zoomed.width / 5f / 20, 0f)) }
            up()
        }
        compose.onNodeWithText("Save").performClick()

        waitFor(hasText("Saving to this listing · 1 photo"), timeoutMillis = 20_000)
        val saved = sizeOf(file)
        assertTrue("width ${saved[0]} of ${upright.width}", abs(saved[0] - upright.width * 0.8) < upright.width * 0.02)
        assertEquals(upright.height, saved[1])
    }

    @Test
    fun aPhotoOnTheListingOpensInTheEditorAndKeepAsIsLeavesItAlone() {
        takeOnePhoto()
        compose.onNodeWithText("Keep as is").performClick()
        waitFor(hasText("Saving to this listing · 1 photo"), timeoutMillis = 20_000)
        val before = photo().readBytes()
        compose.onNodeWithText("Done").performClick()
        waitFor(hasContentDescription("Photo 1"))

        compose.onNodeWithContentDescription("Photo 1").performScrollTo().performClick()
        waitFor(hasText("Photo 1 of 1"))
        compose.onNodeWithText("Flip").performClick()
        compose.onNodeWithText("Keep as is").performClick()

        waitFor(hasContentDescription("Photo 1"))
        assertArrayEquals(before, photo().readBytes())
    }
}
