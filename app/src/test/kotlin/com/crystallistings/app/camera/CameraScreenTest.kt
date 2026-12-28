package com.crystallistings.app.camera

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import com.crystallistings.domain.VideoQuality
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CameraScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var shutters = 0

    private fun show(state: CameraState) {
        compose.setContent {
            CameraScreen(state, onShutter = { shutters++ }, onFlash = {}, onFlip = {}, onDone = {}, preview = { Box(it) })
        }
    }

    @Test
    fun theShutterWaitsWhileAShotIsBeingSaved() {
        show(CameraState("Quartz necklace", "1 photo", shooting = true))

        compose.onNodeWithContentDescription("Take photo").assertIsNotEnabled().performClick()

        assertEquals(0, shutters)
    }

    @Test
    fun theShutterTakesAPhotoWhenReady() {
        show(CameraState("Quartz necklace", "5 photos, 1 video"))

        compose.onNodeWithText("Saving to this listing · 5 photos, 1 video").assertExists()
        compose.onNodeWithContentDescription("Take photo").assertIsEnabled().performClick()

        assertEquals(1, shutters)
    }

    @Test
    fun noLastShotThumbnailBeforeTheFirstPhoto() {
        show(CameraState("Quartz necklace", "0 photos"))

        compose.onNodeWithContentDescription("Last photo").assertDoesNotExist()
    }

    @Test
    fun noSwitchCameraOnAPhoneWithOneCamera() {
        show(CameraState("Quartz necklace", "0 photos", canFlip = false))

        compose.onNodeWithContentDescription("Switch camera").assertDoesNotExist()
    }

    @Test
    fun switchCameraOnAPhoneWithTwo() {
        show(CameraState("Quartz necklace", "0 photos", canFlip = true))

        compose.onNodeWithContentDescription("Switch camera").assertExists()
    }

    private var modes = mutableListOf<CameraMode>()
    private var qualityTaps = 0

    private fun showVideo(state: CameraState) {
        compose.setContent {
            CameraScreen(
                state,
                onShutter = { shutters++ },
                onFlash = {},
                onFlip = {},
                onDone = {},
                preview = { Box(it) },
                onMode = { modes += it },
                onQuality = { qualityTaps++ },
            )
        }
    }

    @Test
    fun photoModeShowsNoVideoQuality() {
        show(CameraState("Quartz necklace", "0 photos", quality = VideoQuality.FHD))

        compose.onNodeWithText("1080p · 30 fps").assertDoesNotExist()
        compose.onNodeWithText("Photo").assertIsSelected()
    }

    @Test
    fun videoModeShowsTheQualityAndARecordButton() {
        showVideo(CameraState("Quartz necklace", "0 photos", mode = CameraMode.Video, quality = VideoQuality.FHD))

        compose.onNodeWithText("Video").assertIsSelected()
        compose.onNodeWithText("1080p · 30 fps").performClick()
        compose.onNodeWithContentDescription("Start recording").assertIsEnabled().performClick()

        assertEquals(1, qualityTaps)
        assertEquals(1, shutters)
    }

    @Test
    fun theToggleSwitchesToTheOtherModeOnly() {
        showVideo(CameraState("Quartz necklace", "0 photos"))

        compose.onNodeWithText("Photo").performClick()
        compose.onNodeWithText("Video").performClick()

        assertEquals(listOf(CameraMode.Video), modes)
    }

    @Test
    fun whileRecordingTheButtonStopsAndShowsHowLongItHasRun() {
        showVideo(CameraState("Quartz necklace", "0 photos", mode = CameraMode.Video, quality = VideoQuality.FHD, recording = true, elapsed = 75_000))

        compose.onNodeWithText("1:15").assertExists()
        compose.onNodeWithText("1080p · 30 fps").assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop recording").assertIsEnabled().performClick()
        compose.onNodeWithText("Photo").assertIsNotEnabled().performClick()
        compose.onNodeWithContentDescription("Switch camera").assertIsNotEnabled()

        assertEquals(1, shutters)
        assertEquals(emptyList<CameraMode>(), modes)
    }

    @Test
    fun theQualityWaitsUntilTheCameraKnowsWhatItCanRecord() {
        showVideo(CameraState("Quartz necklace", "0 photos", mode = CameraMode.Video, quality = null))

        compose.onNodeWithContentDescription("Start recording").assertIsNotEnabled()
        compose.onNodeWithText("This camera can't record video").assertDoesNotExist()
    }

    private var plays = 0

    private fun showLastShot(name: String, state: CameraState) {
        compose.setContent {
            CameraScreen(
                state.copy(lastShot = File("/listing/$name")),
                onShutter = {},
                onFlash = {},
                onFlip = {},
                onDone = {},
                preview = { Box(it) },
                onPlayLast = { plays++ },
            )
        }
    }

    @Test
    fun theLastVideoPlaysWhenTapped() {
        showLastShot("01.mp4", CameraState("Quartz necklace", "1 video", mode = CameraMode.Video))

        val last = compose.onNodeWithContentDescription("Last video")
        last.performClick()

        assertEquals(1, plays)
        assertEquals("Play", last.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
    }

    @Test
    fun theLastPhotoDoesNothingWhenTapped() {
        showLastShot("01.jpg", CameraState("Quartz necklace", "1 photo"))

        compose.onNodeWithContentDescription("Last photo").assertHasNoClickAction().performClick()

        assertEquals(0, plays)
    }

    @Test
    fun theLastVideoWaitsWhileRecording() {
        showLastShot("01.mp4", CameraState("Quartz necklace", "1 video", mode = CameraMode.Video, recording = true))

        compose.onNodeWithContentDescription("Last video").performClick()

        assertEquals(0, plays)
    }

    @Test
    fun theLastVideoWaitsWhileAShotIsBeingSaved() {
        showLastShot("01.mp4", CameraState("Quartz necklace", "1 video", mode = CameraMode.Video, shooting = true))

        compose.onNodeWithContentDescription("Last video").performClick()

        assertEquals(0, plays)
    }

    @Test
    fun flashStepsOffOnAutoAndRoundAgain() {
        assertEquals(listOf(Flash.On, Flash.Auto, Flash.Off), Flash.entries.map { it.next() })
    }
}
