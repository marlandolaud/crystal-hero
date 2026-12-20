package com.crystallistings.app.camera

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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

    @Test
    fun flashStepsOffOnAutoAndRoundAgain() {
        assertEquals(listOf(Flash.On, Flash.Auto, Flash.Off), Flash.entries.map { it.next() })
    }
}
