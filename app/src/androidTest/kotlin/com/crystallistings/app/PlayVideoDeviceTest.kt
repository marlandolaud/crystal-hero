package com.crystallistings.app

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import com.crystallistings.domain.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a device or emulator, with the real camera and ExoPlayer: a recorded video plays, and isn't changed. */
@RunWith(AndroidJUnit4::class)
class PlayVideoDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")

    /** Starts and ends with no listings and the default video setting, so other device tests see a clean app. */
    private val clean = object : ExternalResource() {
        override fun before() = clear()
        override fun after() = clear()
        private fun clear() {
            crystals.deleteRecursively()
            app.listings.rebuildIndex()
            app.videoSettings.quality = VideoQuality.DEFAULT
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.CAMERA))
        .around(clean)
        .around(compose)

    private fun shown(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(matcher: SemanticsMatcher, timeoutMillis: Long = 20_000) = compose.waitUntil(timeoutMillis) { shown(matcher) }

    /** Records about three seconds; false if the emulator's encoder produced nothing, as it now and then does. */
    private fun recordThreeSeconds(): Boolean {
        compose.onNodeWithContentDescription("Start recording").performClick()
        waitFor(hasContentDescription("Stop recording"))
        Thread.sleep(3_000)
        compose.onNodeWithContentDescription("Stop recording").performClick()
        val saved = hasText("Saving to this listing · 0 photos, 1 video")
        compose.waitUntil(20_000) { shown(saved) || shown(hasText("Couldn't record that video. Try again.")) }
        return shown(saved)
    }

    private fun position(): Float =
        compose.onNodeWithContentDescription("Position").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    private fun length(): Float = compose.onNodeWithContentDescription("Position").fetchSemanticsNode()
        .config[SemanticsProperties.ProgressBarRangeInfo].range.endInclusive

    private fun pictureView(view: View = compose.activity.window.decorView): TextureView? = when (view) {
        is TextureView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { pictureView(view.getChildAt(it)) }
        else -> null
    }

    /** Whether the player's picture shows anything but black. */
    private fun somethingToSee(): Boolean {
        var bitmap: Bitmap? = null
        compose.runOnUiThread { bitmap = pictureView()?.bitmap }
        val picture = bitmap ?: return false
        return (0 until 20).any { x ->
            (0 until 20).any { y ->
                val pixel = picture.getPixel(picture.width * x / 20, picture.height * y / 20)
                Color.red(pixel) + Color.green(pixel) + Color.blue(pixel) > 30
            }
        }
    }

    /** The width over the height of the video [file], the right way up. */
    private fun shapeOf(file: File): Float {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            fun number(key: Int) = retriever.extractMetadata(key)!!.toInt()
            val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toFloat()
            val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            return if (number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 == 0) width / height else height / width
        } finally {
            retriever.release()
        }
    }

    @Test
    fun aRecordedVideoPlaysToTheEndAndAgainWithoutChangingItsFile() {
        compose.onNodeWithText("New listing").performClick()
        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        // The keyboard sliding up would move the button from under the tap.
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitFor(hasContentDescription("Take photo"))
        compose.onNodeWithText("Video").performClick()
        waitFor(hasText("p · 30 fps", substring = true))
        if (!recordThreeSeconds()) assertTrue(recordThreeSeconds())
        val video = crystals.walk().single { it.name == "01.mp4" }
        val before = video.readBytes()

        // From the camera, it plays right away: it moves on, and there is a picture, whole and the right way up.
        compose.onNodeWithContentDescription("Last video").performClick()
        waitFor(hasContentDescription("Pause"))
        compose.waitUntil(20_000) { position() > 0f && somethingToSee() }
        var shape = 0f
        compose.runOnUiThread { shape = pictureView()!!.let { it.width.toFloat() / it.height } }
        assertEquals(shapeOf(video), shape, 0.02f)

        // It stops at the end, on the last frame.
        waitFor(hasContentDescription("Play"))
        assertEquals(length(), position())
        assertTrue(somethingToSee())

        // Again from the beginning, both after running to the end and after being moved there.
        compose.onNodeWithContentDescription("Play").performClick()
        waitFor(hasContentDescription("Pause"))
        assertTrue("${position()} of ${length()}", position() < length() / 2)
        compose.onNodeWithContentDescription("Pause").performClick()
        val length = length()
        compose.onNodeWithContentDescription("Position").performSemanticsAction(SemanticsActions.SetProgress) { it(length) }
        // Time for the player to settle there, which it does a moment short of the end.
        Thread.sleep(500)
        compose.onNodeWithContentDescription("Play").performClick()
        waitFor(hasContentDescription("Pause"))
        assertTrue("${position()} of ${length()}", position() < length() / 2)

        compose.onNodeWithContentDescription("Close video").performClick()
        waitFor(hasContentDescription("Start recording"))
        assertTrue(before.contentEquals(video.readBytes()))
    }

    @Test
    fun aFileThatIsntReallyAVideoSaysItCantBePlayed() {
        val listing = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing
        app.listings.addVideo(listing.id, app.listings.newCapture(listing.id, Shot.Video).apply { writeText("Not a video") })
        // Listings was read before this one was saved.
        compose.runOnUiThread { ViewModelProvider(compose.activity)[ListingsViewModel::class.java].reload() }
        waitFor(hasText("Quartz necklace"))
        compose.onNodeWithText("Quartz necklace").performClick()
        waitFor(hasContentDescription("Video 1"))

        compose.onNodeWithContentDescription("Video 1").performScrollTo().performClick()

        waitFor(hasText("Couldn't play this video"))
        compose.onNodeWithContentDescription("Close video").performClick()
        waitFor(hasContentDescription("Video 1"))
    }
}
