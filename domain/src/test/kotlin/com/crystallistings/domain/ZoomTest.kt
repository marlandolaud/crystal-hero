package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Pinch-zoom and drag in the full-screen picture viewer. Mostly a 1000×2000 receipt on a 400×800 screen, where it
 * fits exactly, and a 2000×1000 photo on the same screen, where it fits the width and leaves bands above and below.
 */
class ZoomTest {

    private val receipt = Zoom.fit(pictureWidth = 1000.0, pictureHeight = 2000.0, viewWidth = 400.0, viewHeight = 800.0)

    @Test
    fun `a picture opens fitted, unzoomed and centred`() {
        assertEquals(1.0, receipt.scale)
        assertEquals(0.0, receipt.x)
        assertEquals(0.0, receipt.y)
    }

    @Test
    fun `pinching out zooms in, up to five times`() {
        assertEquals(2.5, receipt.changed(by = 2.5, dx = 0.0, dy = 0.0).scale)
        assertEquals(5.0, receipt.changed(by = 3.0, dx = 0.0, dy = 0.0).changed(by = 3.0, dx = 0.0, dy = 0.0).scale)
    }

    @Test
    fun `pinching in stops at the fitted size`() {
        assertEquals(1.0, receipt.changed(by = 0.5, dx = 0.0, dy = 0.0).scale)
        assertEquals(1.5, receipt.changed(by = 3.0, dx = 0.0, dy = 0.0).changed(by = 0.5, dx = 0.0, dy = 0.0).scale)
    }

    private val photo = Zoom.fit(pictureWidth = 2000.0, pictureHeight = 1000.0, viewWidth = 400.0, viewHeight = 800.0)

    @Test
    fun `a fitted picture can't be dragged`() {
        val dragged = receipt.changed(by = 1.0, dx = 50.0, dy = -30.0)
        assertEquals(0.0, dragged.x)
        assertEquals(0.0, dragged.y)
    }

    @Test
    fun `a zoomed picture drags with her finger`() {
        val dragged = receipt.changed(by = 2.0, dx = 0.0, dy = 0.0).changed(by = 1.0, dx = 50.0, dy = -30.0)
        assertEquals(50.0, dragged.x)
        assertEquals(-30.0, dragged.y)
    }

    @Test
    fun `a zoomed picture stops at its edges`() {
        // At 2x the receipt is 800×1600 on a 400×800 screen: 200 spare each side, 400 above and below.
        val twice = receipt.changed(by = 2.0, dx = 0.0, dy = 0.0)
        val right = twice.changed(by = 1.0, dx = 999.0, dy = 999.0)
        assertEquals(200.0, right.x)
        assertEquals(400.0, right.y)
        val left = twice.changed(by = 1.0, dx = -999.0, dy = -999.0)
        assertEquals(-200.0, left.x)
        assertEquals(-400.0, left.y)
    }

    @Test
    fun `a side that still fits the screen stays centred`() {
        // The photo fits as 400×200; at 2x it is 800×400, still shorter than the screen.
        val dragged = photo.changed(by = 2.0, dx = 0.0, dy = 0.0).changed(by = 1.0, dx = 150.0, dy = 150.0)
        assertEquals(150.0, dragged.x)
        assertEquals(0.0, dragged.y)
        // At 5x it is 2000×1000: 100 spare above and below.
        assertEquals(100.0, photo.changed(by = 5.0, dx = 0.0, dy = 999.0).y)
    }

    @Test
    fun `zooming back out brings a dragged picture back within its edges`() {
        val dragged = receipt.changed(by = 3.0, dx = 0.0, dy = 0.0).changed(by = 1.0, dx = 400.0, dy = -800.0)
        val out = dragged.changed(by = 0.5, dx = 0.0, dy = 0.0)
        // At 1.5x the receipt is 600×1200: 100 spare each side, 200 above and below.
        assertEquals(100.0, out.x)
        assertEquals(-200.0, out.y)
        val fitted = out.changed(by = 0.1, dx = 0.0, dy = 0.0)
        assertEquals(0.0, fitted.x)
        assertEquals(0.0, fitted.y)
    }

    @Test
    fun `a very tall picture fits the screen's height and leaves bands at the sides`() {
        // 1000×4000 on a 400×800 screen fits as 200×800; at 2x it is 400×1600, exactly the screen's width.
        val tall = Zoom.fit(pictureWidth = 1000.0, pictureHeight = 4000.0, viewWidth = 400.0, viewHeight = 800.0)
        val dragged = tall.changed(by = 2.0, dx = 0.0, dy = 0.0).changed(by = 1.0, dx = 150.0, dy = 999.0)
        assertEquals(0.0, dragged.x)
        assertEquals(400.0, dragged.y)
    }
}
