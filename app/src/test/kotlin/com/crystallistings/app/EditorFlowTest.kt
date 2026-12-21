package com.crystallistings.app

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Integration: the crop editor through the real app, folders and image decoding, with a fake camera whose
 * photos are real 80×40 JPEGs (red on the left half, blue on the right).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    private val jpeg: ByteArray = run {
        val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.RED)
        canvas.drawRect(40f, 0f, 80f, 40f, Paint().apply { color = Color.BLUE })
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }.toByteArray()
    }
    private val camera = FakeCamera(bytes = jpeg)

    @Before
    fun useFakeCamera() {
        app.cameraFactory = { camera }
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text, substring)
    }

    private fun waitForDescription(description: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithContentDescription(description)
    }

    private fun listingFolder() = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!

    private fun photo(name: String) = File(listingFolder(), name)

    private fun sizeOf(file: File): List<Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return listOf(options.outWidth, options.outHeight)
    }

    /** Starts Quartz necklace and opens the camera on it. */
    private fun openCamera() {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitForDescription("Take photo")
    }

    /** Takes a photo; the editor opens on it. */
    private fun takePhoto(title: String) {
        waitForDescription("Take photo").performClick()
        waitFor(title)
        waitForDescription("Photo being edited")
    }

    @Test
    fun theEditorOpensOnEachPhotoTaken() {
        openCamera()

        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("Keep as is").performClick()
        waitFor("Saving to this listing · 1 photo")
        takePhoto("Photo 2 of 2")

        compose.onNodeWithText("Free").assertIsDisplayed()
    }

    @Test
    fun keepAsIsLeavesThePhotoByteForByteAsTaken() {
        openCamera()
        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("Rotate").performClick()

        compose.onNodeWithText("Keep as is").performClick()

        waitFor("Saving to this listing · 1 photo")
        assertArrayEquals(jpeg, photo("01.jpg").readBytes())
    }

    @Test
    fun backInTheEditorKeepsThePhotoToo() {
        openCamera()
        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("Flip").performClick()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        waitFor("Saving to this listing · 1 photo")
        assertArrayEquals(jpeg, photo("01.jpg").readBytes())
    }

    @Test
    fun saveWritesTheEditOverTheOriginalAndGoesBackToTheCamera() {
        openCamera()
        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("Rotate").performClick()

        compose.onNodeWithText("Save").performClick()

        waitFor("Saving to this listing · 1 photo")
        assertEquals(listOf(40, 80), sizeOf(photo("01.jpg")))
        assertEquals(listOf("01.jpg", "listing.json"), listingFolder().list()!!.sorted())
        val photos = JSONObject(File(listingFolder(), "listing.json").readText()).getJSONArray("photos")
        assertEquals("01.jpg", photos.getString(0))
        assertEquals(1, photos.length())
    }

    @Test
    fun saveWithNothingChangedLeavesTheFileAlone() {
        openCamera()
        takePhoto("Photo 1 of 1")

        compose.onNodeWithText("Save").performClick()

        waitFor("Saving to this listing · 1 photo")
        assertArrayEquals(jpeg, photo("01.jpg").readBytes())
    }

    @Test
    fun anyPhotoOnTheListingOpensInTheEditorAndItsThumbnailFollowsTheSave() {
        openCamera()
        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("Keep as is").performClick()
        takePhoto("Photo 2 of 2")
        compose.onNodeWithText("Keep as is").performClick()
        waitFor("Done").performClick()
        // Coil keys a file's thumbnail by its path and last-modified time: an older time, so any write shows.
        assertTrue(photo("01.jpg").setLastModified(1_000_000L))

        waitForDescription("Photo 1").performClick()
        waitFor("Photo 1 of 2")
        waitForDescription("Photo being edited")
        compose.onNodeWithText("1:1").performClick()
        compose.onNodeWithText("Save").performClick()

        waitForDescription("Photo 2")
        compose.onNodeWithText("Photo 1 of 2").assertDoesNotExist()
        assertEquals(listOf(40, 40), sizeOf(photo("01.jpg")))
        assertEquals(listOf(80, 40), sizeOf(photo("02.jpg")))
        // So the grid's thumbnail is loaded afresh, not the one cached before.
        assertTrue(photo("01.jpg").lastModified() != 1_000_000L)
    }

    @Test
    fun aVideoOnTheListingDoesNotOpenTheEditor() {
        openCamera()
        waitFor("Video").performClick()
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording").performClick()
        waitFor("Saving to this listing · 0 photos, 1 video")
        compose.onNodeWithText("Done").performClick()

        waitForDescription("Video 1").performClick()

        compose.waitForIdle()
        compose.onNodeWithContentDescription("Photo being edited").assertDoesNotExist()
    }

    @Test
    fun aSaveThatFailsSaysSoAndKeepsTheOriginal() {
        openCamera()
        takePhoto("Photo 1 of 1")
        compose.onNodeWithText("Rotate").performClick()
        val folder = listingFolder()
        assertTrue(folder.setWritable(false))
        try {
            compose.onNodeWithText("Save").performClick()

            waitFor("Couldn't save that photo. Try again.")
            compose.onNodeWithText("Photo 1 of 1").assertIsDisplayed()
            assertArrayEquals(jpeg, photo("01.jpg").readBytes())
        } finally {
            folder.setWritable(true)
        }
        // She can still keep it as it is.
        compose.onNodeWithText("Keep as is").performClick()
        waitFor("Saving to this listing · 1 photo")
    }

    @Test
    fun aPhotoThatCantBeReadCanStillBeKept() {
        camera.bytes = byteArrayOf(-1, -40, -1, -39)
        openCamera()
        waitForDescription("Take photo").performClick()

        waitFor("Couldn't open this photo.")
        compose.onNodeWithText("Keep as is").performClick()

        waitFor("Saving to this listing · 1 photo")
    }
}
