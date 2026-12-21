package com.crystallistings.app.editor

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.AspectPreset
import com.crystallistings.domain.Box
import com.crystallistings.domain.CropEdit
import com.crystallistings.domain.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The crop editor screen, on an 800×600 photo: what she sees, and what Save and Keep as is hand back. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val photo = EditorPhoto(CropEdit.of(800, 600), Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888))
    private val saved = mutableListOf<CropEdit>()
    private var kept = 0

    private fun show(photo: EditorPhoto? = this.photo, failed: Boolean = false, saving: Boolean = false) {
        compose.setContent {
            EditorScreen(
                title = "Photo 2 of 3",
                photo = photo,
                failed = failed,
                saving = saving,
                onSave = { saved += it },
                onKeep = { kept++ },
            )
        }
    }

    private fun save(): CropEdit {
        compose.onNodeWithText("Save").performClick()
        return saved.single()
    }

    private val shownPhoto get() = compose.onNodeWithContentDescription("Photo being edited")

    /** How big the photo is drawn, in screen pixels per photo pixel. */
    private fun scale(): Float = shownPhoto.fetchSemanticsNode().size.width / 800f

    /** Drags from the centre of [node] by ([dx], [dy]) screen pixels, in small steps, then lets go. */
    private fun drag(node: SemanticsNodeInteraction, dx: Float, dy: Float) {
        node.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(dx / 10, dy / 10)) }
            up()
        }
    }

    private fun assertBox(expected: Box, actual: Box) {
        val tolerance = 4.0 // photo pixels: a screen pixel or so at this size
        val pairs = listOf(
            expected.left to actual.left,
            expected.top to actual.top,
            expected.right to actual.right,
            expected.bottom to actual.bottom,
        )
        assertTrue("expected $expected, got $actual", pairs.all { (e, a) -> kotlin.math.abs(e - a) <= tolerance })
    }

    @Test
    fun showsThePhotoWithItsTitleAndEveryControl() {
        show()

        compose.onNodeWithText("Photo 2 of 3").assertIsDisplayed()
        compose.onNodeWithText("Keep as is").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsDisplayed()
        shownPhoto.assertIsDisplayed()
        for (preset in listOf("Free", "1:1", "4:5", "3:4")) compose.onNodeWithText(preset).assertIsDisplayed()
        for (tool in listOf("Rotate", "Flip", "Reset")) compose.onNodeWithText(tool).assertIsDisplayed()
        for (corner in listOf("top left", "top right", "bottom left", "bottom right")) {
            compose.onNodeWithContentDescription("Crop handle, $corner").assertIsDisplayed()
        }
    }

    @Test
    fun keepAsIsAndBackLeaveWithoutSaving() {
        show()

        compose.onNodeWithText("Keep as is").performClick()
        assertEquals(1, kept)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(2, kept)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun saveUntouchedHandsBackTheWholePhotoUnedited() {
        show()

        val edit = save()

        assertFalse(edit.edited)
        assertEquals(Box(0.0, 0.0, 800.0, 600.0), edit.crop)
    }

    @Test
    fun freeIsChosenAtFirstAndAPresetLocksTheBox() {
        show()
        compose.onNodeWithText("Free").assertIsSelected()

        compose.onNodeWithText("1:1").performClick()

        compose.onNodeWithText("1:1").assertIsSelected()
        compose.onNodeWithText("Free").assertIsNotSelected()
        val edit = save()
        assertEquals(AspectPreset.Square, edit.preset)
        assertEquals(Box(100.0, 0.0, 700.0, 600.0), edit.crop)
    }

    @Test
    fun rotateAndFlipAreHandedBackToSave() {
        show()

        compose.onNodeWithText("Rotate").performClick()
        compose.onNodeWithText("Flip").performClick()

        assertEquals(Orientation(quarterTurns = 3).then(Orientation(mirrored = true)), save().orientation)
    }

    @Test
    fun resetGoesBackToTheUntouchedPhoto() {
        show()
        compose.onNodeWithText("4:5").performClick()
        compose.onNodeWithText("Rotate").performClick()

        compose.onNodeWithText("Reset").performClick()

        compose.onNodeWithText("Free").assertIsSelected()
        assertFalse(save().edited)
    }

    @Test
    fun draggingTheBottomRightHandleShrinksTheBox() {
        show()
        val scale = scale()

        drag(compose.onNodeWithContentDescription("Crop handle, bottom right"), -400 * scale, -150 * scale)

        assertBox(Box(0.0, 0.0, 400.0, 450.0), save().crop)
    }

    @Test
    fun draggingTheTopLeftHandleWithAPresetKeepsTheShape() {
        show()
        compose.onNodeWithText("1:1").performClick() // Box(100, 0, 700, 600)
        val scale = scale()

        drag(compose.onNodeWithContentDescription("Crop handle, top left"), 200 * scale, 100 * scale)

        // The width moved 200, the height 100: the width wins.
        assertBox(Box(300.0, 200.0, 700.0, 600.0), save().crop)
    }

    @Test
    fun draggingInsideTheBoxMovesIt() {
        show()
        compose.onNodeWithText("1:1").performClick() // Box(100, 0, 700, 600)
        val scale = scale()

        drag(shownPhoto, -50 * scale, 0f)

        assertBox(Box(50.0, 0.0, 650.0, 600.0), save().crop)
    }

    @Test
    fun aPhotoThatCantBeReadCanOnlyBeKept() {
        show(photo = null, failed = true)

        compose.onNodeWithText("Couldn't open this photo.").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Keep as is").assertIsEnabled().performClick()
        assertEquals(1, kept)
    }

    @Test
    fun whileSavingSaveCantBeTappedAgain() {
        show(saving = true)

        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun whileThePhotoIsLoadingThereIsNothingToSave() {
        show(photo = null)

        compose.onNodeWithText("Photo 2 of 3").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Rotate").assertIsNotEnabled()
    }

    @Test
    fun thePhotoOutsideTheCropBoxIsShaded() {
        val white = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        show(photo = EditorPhoto(CropEdit.of(800, 600), white))
        compose.onNodeWithText("1:1").performClick() // Box(100, 0, 700, 600): the left and right eighths are out

        val bounds = shownPhoto.fetchSemanticsNode().boundsInRoot
        // Drawn the way the window draws it, into a bitmap.
        val view = compose.activity.window.decorView
        val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(screen)) }
        fun brightness(x: Float, y: Float) = android.graphics.Color.red(screen.getPixel(x.toInt(), y.toInt()))
        val middleY = bounds.center.y
        val outside = brightness(bounds.left + bounds.width / 16, middleY)
        val inside = brightness(bounds.left + bounds.width * 3 / 8, middleY + bounds.height / 10)

        assertEquals(255, inside)
        assertTrue("outside $outside", outside < 160)
    }
}
