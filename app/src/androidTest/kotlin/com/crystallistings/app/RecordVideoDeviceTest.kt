package com.crystallistings.app

import android.Manifest
import android.media.CamcorderProfile
import android.os.Build
import androidx.test.filters.SdkSuppress
import android.media.MediaExtractor
import android.media.MediaRecorder
import android.media.MediaFormat
import android.provider.MediaStore
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.crystallistings.domain.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/**
 * UI test on a device or emulator, with the real CameraX camera: a recorded video lands in the listing as an
 * MP4 (H.264, AAC) at the quality the camera said, and not in the gallery.
 */
@RunWith(AndroidJUnit4::class)
class RecordVideoDeviceTest {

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
        .outerRule(GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        .around(clean)
        .around(compose)

    private fun waitFor(matcher: SemanticsMatcher, timeoutMillis: Long = 10_000) {
        compose.waitUntil(timeoutMillis) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun galleryVideos(): Int =
        app.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null, null, null)!!.use { it.count }

    /** The format of each track in the MP4 [file]. */
    private fun tracks(file: File): List<MediaFormat> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            return (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
        } finally {
            extractor.release()
        }
    }

    /** The audio MIME type the back camera's camcorder profile for [quality] records with. */
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
    private fun profileAudioMime(quality: VideoQuality): String {
        val profileQuality = when (quality) {
            VideoQuality.UHD -> CamcorderProfile.QUALITY_2160P
            VideoQuality.FHD -> CamcorderProfile.QUALITY_1080P
            VideoQuality.HD -> CamcorderProfile.QUALITY_720P
        }
        val codec = CamcorderProfile.getAll("0", profileQuality)!!.audioProfiles.first().codec
        return when (codec) {
            MediaRecorder.AudioEncoder.AAC -> MediaFormat.MIMETYPE_AUDIO_AAC
            MediaRecorder.AudioEncoder.AMR_NB -> MediaFormat.MIMETYPE_AUDIO_AMR_NB
            else -> "audio codec $codec"
        }
    }

    /** Records about two seconds, watching the timer; true once it is saved, false if it couldn't be. */
    private fun recordTwoSeconds(): Boolean {
        compose.onNodeWithContentDescription("Start recording").performClick()
        waitFor(hasContentDescription("Stop recording"), timeoutMillis = 20_000)
        // Two seconds of real footage; the on-screen timer runs on the test's clock, so move that on too.
        Thread.sleep(2_000)
        compose.mainClock.advanceTimeBy(2_100)
        waitFor(hasText("0:02"))
        compose.onNodeWithContentDescription("Stop recording").performClick()
        val saved = hasText("Saving to this listing · 0 photos, 1 video")
        val failed = hasText("Couldn't record that video. Try again.")
        compose.waitUntil(20_000) {
            compose.onAllNodes(saved).fetchSemanticsNodes().isNotEmpty() || compose.onAllNodes(failed).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onAllNodes(saved).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.S) // Reads the phone's camcorder profiles.
    fun aVideoIsRecordedIntoTheListingFolderAsAnMp4AtTheQualityShown() {
        val galleryBefore = galleryVideos()
        compose.onNodeWithText("New listing").performClick()
        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitFor(hasContentDescription("Take photo"))

        compose.onNodeWithText("Video").performClick()
        // The setting is 1080p; whatever this phone can do of 1080p, then 720p, is shown before recording.
        waitFor(hasText("p · 30 fps", substring = true), timeoutMillis = 20_000)
        val label = compose.onAllNodes(hasText("p · 30 fps", substring = true)).fetchSemanticsNodes()
            .single().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        val quality = VideoQuality.entries.single { it.label == label }
        // The emulator's encoder now and then produces nothing (no valid data); the app says so and keeps
        // nothing, and she would try again. One retry, so that doesn't fail the test.
        if (!recordTwoSeconds()) {
            compose.onNodeWithText("Couldn't record that video. Try again.").assertIsDisplayed()
            assertEquals(null, crystals.walk().firstOrNull { it.name.endsWith(".mp4") })
            assertTrue(recordTwoSeconds())
        }

        val video = crystals.walk().single { it.name == "01.mp4" }
        assertTrue(File(video.parentFile, "listing.json").readText().contains("\"01.mp4\""))
        val formats = tracks(video)
        val picture = formats.single { it.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, picture.getString(MediaFormat.KEY_MIME))
        val lines = minOf(picture.getInteger(MediaFormat.KEY_WIDTH), picture.getInteger(MediaFormat.KEY_HEIGHT))
        // Asked for 30 fps: never faster. (The rate here is measured from the frames delivered, and a loaded
        // emulator's camera delivers far fewer, so it can't show 30 itself.)
        if (picture.containsKey(MediaFormat.KEY_FRAME_RATE)) {
            val fps = picture.getInteger(MediaFormat.KEY_FRAME_RATE)
            assertTrue("$fps fps", fps in 1..30)
        }
        assertEquals(mapOf(VideoQuality.UHD to 2160, VideoQuality.FHD to 1080, VideoQuality.HD to 720)[quality], lines)
        // Sound is the phone's own camcorder choice for this quality, never re-encoded: AAC on phones, while the
        // emulator's profile asks for AMR-NB.
        val sound = formats.single { it.getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
        assertEquals(profileAudioMime(quality), sound.getString(MediaFormat.KEY_MIME))
        assertEquals(galleryBefore, galleryVideos())
        compose.onNodeWithContentDescription("Last video").assertIsDisplayed()

        compose.onNodeWithText("Done").performClick()
        // Its length, read from the file, under a play badge; the keyboard may still be up, so scroll to it.
        waitFor(hasText("0:0", substring = true))
        compose.onNodeWithText("0:0", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Video 1", substring = true).assertExists()
    }
}
