package com.crystallistings.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The status chip's colour says where a listing stands, as in docs/mockups/Main.dc.html. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StatusChipTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The colour of the chip's text: its darkest pixel, where a letter's stroke is solid. */
    private fun textColour(status: String): Int {
        compose.setContent { Box(Modifier.background(Color.White).testTag("chip")) { StatusChip(status) } }
        val bounds = compose.onNodeWithTag("chip").fetchSemanticsNode().boundsInRoot
        // Drawn the way the window draws it, into a bitmap (captureToImage hangs under Robolectric).
        val view = compose.activity.window.decorView
        val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(screen)) }
        val pixels = (bounds.left.toInt() until bounds.right.toInt()).flatMap { x ->
            (bounds.top.toInt() until bounds.bottom.toInt()).map { y -> screen.getPixel(x, y) and 0xFFFFFF }
        }
        return pixels.minBy { (it shr 16 and 0xFF) + (it shr 8 and 0xFF) + (it and 0xFF) }
    }

    private fun assertColour(expected: Int, status: String) {
        val actual = textColour(status)
        val close = listOf(16, 8, 0).all { abs((expected shr it and 0xFF) - (actual shr it and 0xFF)) <= 6 }
        assertTrue("$status is #%06X, not #%06X".format(actual, expected), close)
    }

    @Test
    fun onPhoneIsAmber() = assertColour(0xB4530A, "On phone")

    @Test
    fun onShareIsGreen() = assertColour(0x1F7A4D, "On share")

    @Test
    fun uploadingIsBlue() = assertColour(0x2F5FB3, "Uploading 5 of 8")

    @Test
    fun waitingForHomeWiFiIsBlue() = assertColour(0x2F5FB3, "Waiting for home Wi-Fi")

    @Test
    fun couldntSendIsRed() = assertColour(0xB3261E, "Couldn't send: Wrong username or password")
}
