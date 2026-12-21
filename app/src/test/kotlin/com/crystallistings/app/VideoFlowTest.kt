package com.crystallistings.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.camera.CameraMode
import com.crystallistings.app.camera.Lens
import com.crystallistings.domain.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import java.io.File

private const val PERMISSION_NAMES = "android.content.pm.extra.REQUEST_PERMISSIONS_NAMES"
private const val PERMISSION_RESULTS = "android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS"

/** Integration: recording video into a listing, through the real app, folders and index, with a fake camera. */
@RunWith(AndroidJUnit4::class)
class VideoFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private val camera = FakeCamera()

    @Before
    fun useFakeCamera() {
        app.cameraFactory = { camera }
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun grantMicrophone() = shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text, substring)
    }

    /** The editor opens on each photo taken: keep it as it is, back to the camera. */
    private fun keepAsIs() {
        waitFor("Keep as is").performClick()
    }

    private fun waitForDescription(description: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithContentDescription(description)
    }

    /** Opens the camera on a new listing and switches it to video. */
    private fun videoCameraOnNew(title: String = "Quartz necklace") {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput(title)
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitForDescription("Take photo")
        compose.onNodeWithText("Video").performClick()
    }

    private fun record() {
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording").performClick()
    }

    private fun listingFolder() = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!

    /** The permission the app asked for last, answered as if she tapped Allow or Don't allow. */
    private fun answerMicrophone(granted: Boolean) {
        val shadow = shadowOf(compose.activity)
        var request: Intent? = null
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Video")).fetchSemanticsNodes()
            request = shadow.nextStartedActivityForResult?.intent
            request != null
        }
        val asked = request!!.getStringArrayExtra(PERMISSION_NAMES)!!
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), asked.toList())
        if (granted) grantMicrophone()
        val result = if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        shadow.receiveResult(request, Activity.RESULT_OK, Intent().putExtra(PERMISSION_NAMES, asked).putExtra(PERMISSION_RESULTS, intArrayOf(result)))
    }

    @Test
    fun aVideoIsSavedIntoTheListingUnchangedAndListedInListingJson() {
        grantMicrophone()
        camera.videoBytes = ByteArray(2048) { (it * 3).toByte() }
        videoCameraOnNew()

        record()

        waitFor("Saving to this listing · 0 photos, 1 video").assertIsDisplayed()
        val folder = listingFolder()
        assertEquals(listOf("01.mp4", "listing.json"), folder.list()!!.sorted())
        assertEquals(camera.videoBytes.toList(), File(folder, "01.mp4").readBytes().toList())
        assertEquals(true, File(folder, "listing.json").readText().contains("\"01.mp4\""))
        assertEquals(listOf(FakeCamera.Recorded(Lens.Back, VideoQuality.FHD, audio = true)), camera.videos)
        compose.onNodeWithContentDescription("Last video").assertIsDisplayed()
    }

    @Test
    fun theCameraShowsTheQualityItWillRecordAt() {
        grantMicrophone()
        videoCameraOnNew()

        waitFor("1080p · 30 fps").assertIsDisplayed()
        assertEquals(CameraMode.Video, camera.mode)
        assertEquals(VideoQuality.FHD, camera.quality)
    }

    @Test
    fun aPhoneWithout1080pRecordsAtTheNextQualityDownAndSaysSo() {
        grantMicrophone()
        camera.qualities = setOf(VideoQuality.HD)
        videoCameraOnNew()

        waitFor("720p · 30 fps").assertIsDisplayed()
        record()
        waitFor("Saving to this listing · 0 photos, 1 video")

        assertEquals(VideoQuality.HD, camera.videos.single().quality)
    }

    @Test
    fun theQualityLabelSwitchesTheSettingTo4KAndItIsKept() {
        grantMicrophone()
        videoCameraOnNew()

        waitFor("1080p · 30 fps").performClick()

        waitFor("4K · 30 fps").assertIsDisplayed()
        assertEquals(VideoQuality.UHD, camera.quality)
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitForDescription("Take photo")
        compose.onNodeWithText("Video").performClick()
        waitFor("4K · 30 fps").assertIsDisplayed()
    }

    @Test
    fun the4KSettingOnAPhoneWithout4KRecords1080p() {
        grantMicrophone()
        camera.qualities = setOf(VideoQuality.FHD, VideoQuality.HD)
        app.videoSettings.quality = VideoQuality.UHD
        videoCameraOnNew()

        waitFor("1080p · 30 fps").assertIsDisplayed()
        assertEquals(VideoQuality.FHD, camera.quality)
    }

    @Test
    fun theMicrophoneIsAskedForWhenSwitchingToVideo() {
        videoCameraOnNew()

        answerMicrophone(granted = true)
        record()

        waitFor("Saving to this listing · 0 photos, 1 video")
        assertEquals(true, camera.videos.single().audio)
    }

    @Test
    fun aRefusedMicrophoneStillRecordsWithoutSound() {
        videoCameraOnNew()

        answerMicrophone(granted = false)

        waitFor("No sound: the microphone isn't allowed").assertIsDisplayed()
        record()
        waitFor("Saving to this listing · 0 photos, 1 video")
        assertEquals(false, camera.videos.single().audio)
        assertEquals(listOf("01.mp4", "listing.json"), listingFolder().list()!!.sorted())
    }

    @Test
    fun theMicrophoneIsAskedForOnlyOncePerVisit() {
        videoCameraOnNew()
        answerMicrophone(granted = false)

        compose.onNodeWithText("Photo").performClick()
        compose.onNodeWithText("Video").performClick()
        waitForDescription("Start recording")

        assertNull(shadowOf(compose.activity).nextStartedActivityForResult)
    }

    @Test
    fun aVideoThatCouldntBeRecordedSavesNothing() {
        grantMicrophone()
        camera.recordingFails = true
        videoCameraOnNew()

        record()

        waitFor("Couldn't record that video. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Saving to this listing · 0 photos").assertIsDisplayed()
        assertEquals(listOf("listing.json"), listingFolder().list()!!.toList())
    }

    @Test
    fun aRecordingThatWontStartSavesNothing() {
        grantMicrophone()
        camera.recordingWontStart = true
        videoCameraOnNew()

        waitForDescription("Start recording").performClick()

        waitFor("Couldn't record that video. Try again.").assertIsDisplayed()
        waitForDescription("Start recording")
        assertEquals(listOf("listing.json"), listingFolder().list()!!.toList())
    }

    @Test
    fun aCameraThatCantRecordVideoSaysSo() {
        grantMicrophone()
        camera.qualities = emptySet()
        videoCameraOnNew()

        waitFor("This camera can't record video").assertIsDisplayed()
        compose.onNodeWithContentDescription("Start recording").assertIsNotEnabled()
    }

    @Test
    fun doneWhileRecordingSavesTheVideoFirst() {
        grantMicrophone()
        videoCameraOnNew()
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording")

        compose.onNodeWithText("Done").performClick()

        waitForDescription("Video 1").assertIsDisplayed()
        assertEquals(0, camera.recording)
        assertEquals(listOf("01.mp4", "listing.json"), listingFolder().list()!!.sorted())
    }

    @Test
    fun backWhileRecordingSavesTheVideoFirst() {
        grantMicrophone()
        videoCameraOnNew()
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording")

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        waitForDescription("Video 1").assertIsDisplayed()
        assertEquals(listOf("01.mp4", "listing.json"), listingFolder().list()!!.sorted())
    }

    @Test
    fun theScreenDoesntRotateWhileRecordingSoTheClipIsntLost() {
        grantMicrophone()
        videoCameraOnNew()

        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording")
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, compose.activity.requestedOrientation)

        compose.onNodeWithContentDescription("Stop recording").performClick()
        waitFor("Saving to this listing · 0 photos, 1 video")
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
    }

    @Test
    fun theListingShowsTheVideoWithAPlayBadgeAndItsDuration() {
        grantMicrophone()
        videoCameraOnNew()
        record()
        waitFor("Saving to this listing · 0 photos, 1 video")
        val video = File(listingFolder(), "01.mp4")
        ShadowMediaMetadataRetriever.addMetadata(video.path, MediaMetadataRetriever.METADATA_KEY_DURATION, "24000")

        compose.onNodeWithText("Done").performClick()

        waitForDescription("Video 1, 0:24").assertIsDisplayed()
        compose.onNodeWithText("0:24").assertIsDisplayed()
    }

    @Test
    fun listingsCountTheVideo() {
        grantMicrophone()
        videoCameraOnNew()
        compose.onNodeWithText("Photo").performClick()
        waitForDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 1 photo")
        compose.onNodeWithText("Video").performClick()
        record()
        waitFor("Saving to this listing · 1 photo, 1 video")
        compose.onNodeWithText("Done").performClick()
        waitForDescription("Video 2")

        compose.onNodeWithContentDescription("Back").performClick()

        waitFor("1 photo, 1 video", substring = true).assertIsDisplayed()
    }
}
