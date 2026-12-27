package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Zoom in the crop editor: a 1000×2000 photo in a 450×850 space with 25 kept clear around it for the handles, so it
 * fits as 400×800. Points are from the centre of the space, as [Zoom.x] and [Zoom.y] are.
 */
class EditorZoomTest {

    private val fitted =
        Zoom.fitInside(pictureWidth = 1000.0, pictureHeight = 2000.0, viewWidth = 450.0, viewHeight = 850.0, margin = 25.0)

    private fun Zoom.pinchedAt(x: Double, y: Double, by: Double) = pinched(by, x, y, x, y)

    private fun assertZoom(scale: Double, x: Double, y: Double, actual: Zoom) =
        assertEquals(listOf(scale, x, y), listOf(actual.scale, actual.x, actual.y))

    @Test
    fun `the photo opens fitted inside its margin`() {
        assertZoom(1.0, 0.0, 0.0, fitted)
        assertEquals(400.0, fitted.width)
        assertEquals(800.0, fitted.height)
    }

    @Test
    fun `a tall photo fits between the margins above and below`() {
        val tall =
            Zoom.fitInside(pictureWidth = 1000.0, pictureHeight = 4000.0, viewWidth = 450.0, viewHeight = 850.0, margin = 25.0)
        assertEquals(200.0, tall.width)
        assertEquals(800.0, tall.height)
    }

    @Test
    fun `zoomed, the photo is drawn that much bigger`() {
        val twice = fitted.pinchedAt(0.0, 0.0, by = 2.0)
        assertEquals(800.0, twice.width)
        assertEquals(1600.0, twice.height)
    }

    @Test
    fun `the point between her fingers stays put`() {
        // What is 100 right of and 60 above the centre is twice as far from it at 2x, so the photo moves back by that.
        val twice = fitted.pinchedAt(100.0, -60.0, by = 2.0)
        assertZoom(2.0, -100.0, 60.0, twice)
        // That spot of the photo is still under (100, -60) at 4x.
        assertZoom(4.0, -300.0, 180.0, twice.pinchedAt(100.0, -60.0, by = 2.0))
    }

    @Test
    fun `the photo follows two fingers that move while they pinch`() {
        assertZoom(2.0, -70.0, 100.0, fitted.pinched(by = 2.0, fromX = 100.0, fromY = -60.0, toX = 130.0, toY = -20.0))
    }

    @Test
    fun `pinching stops at five times and at the whole photo`() {
        val most = fitted.pinchedAt(100.0, 0.0, by = 20.0)
        // Still around her fingers: five times, not twenty.
        assertZoom(5.0, -400.0, 0.0, most)
        assertZoom(5.0, -400.0, 0.0, most.pinchedAt(-50.0, 90.0, by = 2.0))
        assertZoom(1.0, 0.0, 0.0, most.pinchedAt(100.0, 70.0, by = 0.01))
    }

    @Test
    fun `the photo's edge stops at the margin, leaving room for the handles`() {
        val twice = fitted.pinchedAt(0.0, 0.0, by = 2.0)
        // At 2x it is 800×1600. Moved 200 right, its left edge is 200 left of the centre: 25 inside the space.
        assertZoom(2.0, 200.0, 400.0, twice.pinched(1.0, 0.0, 0.0, 999.0, 999.0))
        assertZoom(2.0, -200.0, -400.0, twice.pinched(1.0, 0.0, 0.0, -999.0, -999.0))
    }

    /** Fits as 400×200, with bands above and below. */
    private val landscape =
        Zoom.fitInside(pictureWidth = 2000.0, pictureHeight = 1000.0, viewWidth = 450.0, viewHeight = 850.0, margin = 25.0)

    @Test
    fun `the point between her fingers stays put on a photo shorter than the space`() {
        assertZoom(3.0, 0.0, -160.0, landscape.pinchedAt(0.0, 80.0, by = 3.0))
        assertZoom(1.0, 0.0, 0.0, landscape.pinched(1.0, 0.0, 0.0, 50.0, 50.0))
    }

    @Test
    fun `an edge comes no further in than when the whole photo is shown`() {
        // At 3x it is 1200×600. Fitted, its edges are 200 and 100 from the centre.
        val down = landscape.pinchedAt(0.0, 0.0, by = 3.0).pinched(1.0, 0.0, 0.0, 999.0, 999.0)
        assertZoom(3.0, 400.0, 200.0, down)
    }

    @Test
    fun `a double-tap on the fitted photo zooms in on that spot`() {
        assertZoom(2.5, -90.0, 45.0, fitted.doubleTapped(60.0, -30.0))
    }

    @Test
    fun `a photo zoomed too little to see counts as fitted for a double-tap`() {
        assertEquals(2.5, fitted.pinchedAt(0.0, 0.0, by = 1.04).doubleTapped(60.0, -30.0).scale, 1e-9)
        assertEquals(1.0, fitted.pinchedAt(0.0, 0.0, by = 1.06).doubleTapped(60.0, -30.0).scale)
    }

    @Test
    fun `a double-tap on a zoomed photo shows the whole photo again`() {
        assertZoom(1.0, 0.0, 0.0, fitted.pinchedAt(80.0, 90.0, by = 1.5).doubleTapped(60.0, -30.0))
    }
}
