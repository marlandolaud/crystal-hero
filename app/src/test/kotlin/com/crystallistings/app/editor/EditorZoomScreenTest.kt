package com.crystallistings.app.editor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import kotlin.math.abs

/** Zoom in the crop editor, on an 800×600 photo: what her fingers do to the view and to the crop. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorZoomScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val whole = Box(0.0, 0.0, 800.0, 600.0)
    private var photo by mutableStateOf(photo(Color.WHITE))
    private val saved = mutableListOf<CropEdit>()
    private val asked = mutableListOf<DetailView>()

    private fun photo(colour: Int, width: Int = 80, height: Int = 60, edit: CropEdit = CropEdit.of(800, 600)) =
        EditorPhoto(edit, Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) })

    /** The editor on [photo]. [detail] is what reading the visible part of the file gives. */
    private fun show(detail: (DetailView) -> PhotoDetail? = { null }) {
        compose.setContent {
            EditorScreen(
                title = "Photo 2 of 3",
                photo = photo,
                failed = false,
                saving = false,
                onSave = { saved += it },
                onKeep = {},
                detail = {
                    asked += it
                    detail(it)
                },
            )
        }
    }

    private fun save(): CropEdit {
        compose.onNodeWithText("Save").performClick()
        return saved.last()
    }

    /** Where the photo is drawn, zoomed or not, whether or not all of it is in view. */
    private fun drawn(): Rect {
        val node = compose.onNodeWithContentDescription("Photo being edited").fetchSemanticsNode()
        return Rect(node.positionInRoot, Offset(node.positionInRoot.x + node.size.width, node.positionInRoot.y + node.size.height))
    }

    /** Screen pixels per photo pixel. */
    private fun scale() = drawn().width / 800

    /** Where the photo pixel ([x], [y]) is on screen. */
    private fun at(x: Int, y: Int) = drawn().let { Offset(it.left + x * it.width / 800, it.top + y * it.height / 600) }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput(gesture)
        compose.waitForIdle()
    }

    /** Two fingers either side of [around] move apart (or together) until they are [by] times as far apart. */
    private fun pinch(around: Offset, by: Float) = touch {
        val near = Offset(if (by > 1) 20f else 20f / by, 0f)
        down(0, around - near)
        down(1, around + near)
        for (step in 1..10) {
            val reach = near * (1 + (by - 1) * step / 10)
            updatePointerTo(0, around - reach)
            updatePointerTo(1, around + reach)
            move()
        }
        up(0)
        up(1)
    }

    /** Two fingers move by [by] together. */
    private fun twoFingerDrag(from: Offset, by: Offset) = touch {
        down(0, from - Offset(20f, 0f))
        down(1, from + Offset(20f, 0f))
        repeat(10) {
            updatePointerBy(0, by / 10f)
            updatePointerBy(1, by / 10f)
            move()
        }
        up(0)
        up(1)
    }

    private fun drag(from: Offset, by: Offset) = touch {
        down(from)
        repeat(10) { moveBy(by / 10f) }
        up()
    }

    private fun doubleTap(spot: Offset, apart: Offset = Offset.Zero, pause: Long = 100, jitter: Offset = Offset.Zero) = touch {
        for (tap in listOf(spot, spot + apart)) {
            down(tap)
            moveBy(jitter)
            up()
            advanceEventTime(pause)
        }
    }

    private fun assertNear(expected: Offset, actual: Offset, within: Float = 2f) =
        assertTrue("expected $expected, got $actual", (expected - actual).getDistance() <= within)

    private fun assertBox(expected: Box, actual: Box) {
        val off = listOf(
            expected.left - actual.left, expected.top - actual.top,
            expected.right - actual.right, expected.bottom - actual.bottom,
        )
        assertTrue("expected $expected, got $actual", off.all { abs(it) <= 4 })
    }

    /** The colour drawn at [spot], as the window draws it. */
    private fun pixel(spot: Offset): Int {
        val view = compose.activity.window.decorView
        val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(screen)) }
        return screen.getPixel(spot.x.toInt(), spot.y.toInt())
    }

    @Test
    fun aPinchZoomsAroundHerFingersAndLeavesTheCropAlone() {
        show()
        val fitted = drawn()
        val spot = at(500, 250)

        pinch(spot, by = 3f)

        assertEquals(3f, drawn().width / fitted.width, 0.05f)
        assertNear(spot, at(500, 250))
        val edit = save()
        assertFalse(edit.edited)
        assertEquals(whole, edit.crop)
    }

    @Test
    fun pinchingStopsAtFiveTimesAndAtTheWholePhoto() {
        show()
        val fitted = drawn()

        repeat(3) { pinch(fitted.center, by = 3f) }
        assertEquals(5f, drawn().width / fitted.width, 0.05f)

        repeat(3) { pinch(fitted.center, by = 0.3f) }
        assertEquals(fitted, drawn())
    }

    @Test
    fun aTwoFingerDragMovesTheViewOnly() {
        show()
        pinch(drawn().center, by = 4f)
        val before = drawn()

        twoFingerDrag(before.center, Offset(40f, -30f))

        assertNear(before.topLeft + Offset(40f, -30f), drawn().topLeft)
        assertEquals(before.size, drawn().size)
        assertEquals(whole, save().crop)
    }

    @Test
    fun zoomedInACornerFollowsTheFinger() {
        show()
        compose.onNodeWithText("1:1").performClick() // Box(100, 0, 700, 600)
        compose.onNodeWithText("Free").performClick()
        pinch(at(700, 600), by = 3f)

        drag(at(700, 600), Offset(-300f, -225f))

        val scale = scale()
        assertBox(Box(100.0, 0.0, 700.0 - 300 / scale, 600.0 - 225 / scale), save().crop)
    }

    @Test
    fun zoomedInTheBoxFollowsTheFinger() {
        show()
        compose.onNodeWithText("1:1").performClick() // Box(100, 0, 700, 600)
        val middle = at(400, 300)
        pinch(middle, by = 3f)

        drag(middle, Offset(-250f, 0f))

        val moved = 250.0 / scale()
        assertBox(Box(100 - moved, 0.0, 700 - moved, 600.0), save().crop)
    }

    @Test
    fun aSecondFingerTurnsADragIntoAZoomAndPutsTheCropBack() {
        show()
        drag(at(800, 600), Offset(-60f, -45f))
        val before = save().crop
        val fitted = drawn()
        val corner = at(before.right.toInt(), before.bottom.toInt())

        touch {
            down(0, corner)
            repeat(5) { moveBy(0, Offset(-10f, -8f)) }
            down(1, corner + Offset(-90f, -40f))
            repeat(5) { moveBy(1, Offset(-10f, 0f)) }
            up(1)
            // The finger still down does nothing now.
            repeat(5) { moveBy(0, Offset(-10f, -10f)) }
            up(0)
        }

        assertEquals(before, save().crop)
        assertTrue(drawn().width > fitted.width * 1.2f)
        // Her next drag works as ever.
        val now = drawn()
        drag(now.center.let { Offset(at(300, 0).x, at(0, 200).y) }, Offset(-30f, 0f))
        assertEquals(now, drawn())
    }

    @Test
    fun aCornerAtThePhotosEdgeCanBeReachedAndDraggedAtFiveTimes() {
        show()
        val room = drawn()
        repeat(2) { pinch(room.center, by = 3f) }

        repeat(12) { twoFingerDrag(room.center, Offset(-200f, -200f)) }

        // As far in as when the whole photo is shown, so all of the handle is in view.
        assertEquals(room.right, drawn().right, 1.5f)
        assertEquals(room.bottom, drawn().bottom, 1.5f)
        val corner = at(800, 600)
        drag(corner, Offset(-620f, -310f))
        val scale = scale()
        assertBox(Box(0.0, 0.0, 800.0 - 620 / scale, 600.0 - 310 / scale), save().crop)
    }

    @Test
    fun aDoubleTapZoomsInOnThatSpotAndAnotherShowsTheWholePhoto() {
        show()
        val fitted = drawn()
        val spot = at(500, 350)

        doubleTap(spot, jitter = Offset(3f, 2f))

        assertEquals(2.5f, drawn().width / fitted.width, 0.05f)
        assertNear(spot, at(500, 350), within = 6f)
        assertEquals("the taps' wobble isn't a crop", whole, save().crop)

        doubleTap(spot)

        assertEquals(fitted, drawn())
        assertEquals(whole, save().crop)
    }

    @Test
    fun aDoubleTapOnACornerHandleNeverChangesTheCrop() {
        show()
        val fitted = drawn()

        doubleTap(at(800, 600), jitter = Offset(-4f, -3f))

        assertEquals(2.5f, drawn().width / fitted.width, 0.05f)
        assertEquals(whole, save().crop)
    }

    @Test
    fun twoTapsFarApartInTimeOrPlaceAreNotADoubleTap() {
        show()
        val fitted = drawn()

        doubleTap(at(400, 300), pause = 1_000)
        assertEquals(fitted, drawn())

        doubleTap(at(150, 150), apart = Offset(150f, 0f))
        assertEquals(fitted, drawn())
    }

    @Test
    fun aTapThenADragIsADrag() {
        show()
        val fitted = drawn()
        val corner = at(800, 600)

        touch {
            down(corner)
            up()
            advanceEventTime(100)
            down(corner)
            repeat(10) { moveBy(Offset(-6f, 0f)) }
            up()
        }

        assertEquals(fitted, drawn())
        assertBox(Box(0.0, 0.0, 800 - 60.0 / scale(), 600.0), save().crop)
    }

    @Test
    fun aLongPressIsNotATap() {
        show()
        val fitted = drawn()

        touch {
            repeat(2) {
                down(fitted.center)
                advanceEventTime(1_000)
                up()
                advanceEventTime(100)
            }
        }

        assertEquals(fitted, drawn())
    }

    @Test
    fun resetRotateFlipAndEachPresetGoBackToTheWholePhoto() {
        show()
        for (control in listOf("Reset", "Rotate", "Rotate", "Flip", "1:1", "4:5", "3:4", "Free", "Free", "Reset")) {
            val before = drawn()
            pinch(before.center, by = 3f)
            assertTrue(control, drawn().width > before.width * 2.5f)

            compose.onNodeWithText(control).performClick()

            // A quarter turn swaps its sides; everything else leaves it as it was before the pinch.
            val now = drawn()
            if (control == "Rotate") {
                assertEquals(control, before.height / before.width, now.width / now.height, 0.02f)
                assertNear(before.center, now.center)
                assertTrue(control, now.height < compose.onRoot().fetchSemanticsNode().size.height)
            } else {
                assertEquals(control, before, now)
            }
        }
    }

    @Test
    fun eachPhotoOpensFitted() {
        show()
        val fitted = drawn()
        pinch(fitted.center, by = 3f)

        photo = photo(Color.RED)
        compose.waitForIdle()

        assertEquals(fitted, drawn())
    }

    @Test
    fun aZoomedPhotoStaysInsideTheEditingArea() {
        photo = photo(Color.RED)
        show()
        val fitted = drawn()
        // Just left of the space, above it (the title row) and below it (the presets).
        val chip = compose.onNodeWithText("1:1").fetchSemanticsNode().boundsInRoot
        val outside = listOf(
            Offset(3f, fitted.center.y),
            Offset(fitted.center.x, 8f),
            Offset(3f, chip.center.y),
        )
        val before = outside.map(::pixel)

        repeat(2) { pinch(fitted.center, by = 3f) }

        assertEquals(before, outside.map(::pixel))
        assertEquals(Color.RED, pixel(Offset(fitted.center.x + 5, fitted.top - 20)))
        // Nor can the hidden parts of it be touched there: this would move the 1:1 box.
        compose.onNodeWithText("1:1").performClick()
        pinch(fitted.center, by = 5f)
        drag(Offset(3f, chip.center.y), Offset(60f, 0f))
        assertBox(Box(100.0, 0.0, 700.0, 600.0), save().crop)
    }

    @Test
    fun zoomedInTheVisiblePartIsShownFromTheFile() {
        val blue = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        show(detail = { PhotoDetail(it.part, blue) })
        val middle = at(500, 250)

        compose.mainClock.advanceTimeBy(1_000)
        asked.clear()

        pinch(middle, by = 4f)
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        val view = asked.last()
        assertEquals(Orientation.Upright, view.orientation)
        assertEquals(scale().toDouble(), view.scale, 0.01)
        assertTrue("${view.part}", view.part.width < 400 && view.part.left > 200 && view.part.right > 500)
        assertEquals(Color.BLUE, pixel(at(500, 250) + Offset(7f, 7f)))
        assertEquals("one read once her fingers stop, not one a frame", 1, asked.size)
    }

    @Test
    fun detailGoesWithTheZoomAndTheTurn() {
        val blue = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        // A big photo, with a preview sharp enough for the whole of it on this screen.
        photo = photo(Color.WHITE, width = 2000, height = 1500, edit = CropEdit.of(8000, 6000))
        show(detail = { PhotoDetail(it.part, blue) })
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue("fitted, the preview is enough", asked.isEmpty())
        val middle = drawn().center + Offset(7f, 7f)
        pinch(drawn().center, by = 4f)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(Color.BLUE, pixel(middle))

        compose.onNodeWithText("Rotate").performClick()
        compose.mainClock.advanceTimeBy(1_000)

        assertEquals(Color.WHITE, pixel(middle))
    }

    @Test
    fun withoutDetailThePreviewStaysAndEditingCarriesOn() {
        show(detail = { null })

        pinch(at(800, 600), by = 3f)
        compose.mainClock.advanceTimeBy(1_000)

        assertTrue(asked.isNotEmpty())
        assertEquals(Color.WHITE, pixel(at(700, 500) + Offset(5f, 5f)))
        drag(at(800, 600), Offset(-190f, 0f))
        assertBox(Box(0.0, 0.0, 800 - 190.0 / scale(), 600.0), save().crop)
    }

    @Test
    fun aPhotoShownWholeInItsPreviewIsNeverReadAgain() {
        photo = photo(Color.WHITE, width = 800, height = 600)
        show()

        repeat(2) { pinch(drawn().center, by = 3f) }
        compose.mainClock.advanceTimeBy(1_000)

        assertTrue(asked.isEmpty())
    }
}
