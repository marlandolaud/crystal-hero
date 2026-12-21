package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * An orientation turns and mirrors a photo's pixels. Worked on a 4×2 photo whose top-left corner is the point
 * (0, 0) and whose top-right corner is (4, 0): where those two corners end up says what the orientation did.
 */
class OrientationTest {

    private fun Orientation.topLeft() = map(0.0, 0.0, 4, 2)
    private fun Orientation.topRight() = map(4.0, 0.0, 4, 2)

    @Test
    fun `upright leaves the photo as it is`() {
        assertEquals(Point(0.0, 0.0), Orientation.Upright.topLeft())
        assertEquals(Point(4.0, 0.0), Orientation.Upright.topRight())
        assertEquals(Size(4, 2), Orientation.Upright.size(4, 2))
    }

    @Test
    fun `a clockwise quarter turn puts the top-left corner top-right and swaps width and height`() {
        val turned = Orientation(quarterTurns = 1)
        assertEquals(Point(2.0, 0.0), turned.topLeft())
        assertEquals(Point(2.0, 4.0), turned.topRight())
        assertEquals(Size(2, 4), turned.size(4, 2))
    }

    @Test
    fun `a half turn puts the photo upside down`() {
        val turned = Orientation(quarterTurns = 2)
        assertEquals(Point(4.0, 2.0), turned.topLeft())
        assertEquals(Point(0.0, 2.0), turned.topRight())
        assertEquals(Size(4, 2), turned.size(4, 2))
    }

    @Test
    fun `three quarter turns are a quarter turn anticlockwise`() {
        val turned = Orientation(quarterTurns = 3)
        assertEquals(Point(0.0, 4.0), turned.topLeft())
        assertEquals(Point(0.0, 0.0), turned.topRight())
        assertEquals(Size(2, 4), turned.size(4, 2))
    }

    @Test
    fun `mirrored swaps left and right, then turns`() {
        assertEquals(Point(4.0, 0.0), Orientation(mirrored = true).topLeft())
        assertEquals(Point(0.0, 0.0), Orientation(mirrored = true).topRight())
        // Mirrored, then a quarter turn clockwise: what was top-left is now bottom-right.
        assertEquals(Point(2.0, 4.0), Orientation(1, mirrored = true).topLeft())
    }

    @Test
    fun `turns are counted modulo four`() {
        assertEquals(Orientation(quarterTurns = 1), Orientation(quarterTurns = 5))
        assertEquals(Orientation(quarterTurns = 3), Orientation(quarterTurns = -1))
        assertEquals(2, Orientation(quarterTurns = 6).quarterTurns)
        assertEquals(true, Orientation(mirrored = true).mirrored)
        assertEquals(false, Orientation(quarterTurns = 1).mirrored)
    }

    @Test
    fun `then applies one orientation after another`() {
        val quarter = Orientation(quarterTurns = 1)
        val mirror = Orientation(mirrored = true)
        assertEquals(Orientation(quarterTurns = 2), quarter.then(quarter))
        assertEquals(Orientation.Upright, Orientation(quarterTurns = 3).then(quarter))
        // Turn, then mirror: the same as mirroring first, then turning the other way.
        assertEquals(Orientation(quarterTurns = 3, mirrored = true), quarter.then(mirror))
        assertEquals(Orientation(quarterTurns = 1, mirrored = true), mirror.then(quarter))
        assertEquals(Orientation.Upright, mirror.then(mirror))
        // Checked on the pixels too: then is the same as mapping twice.
        val first = quarter.map(1.0, 0.0, 4, 2)
        assertEquals(mirror.map(first.x, first.y, 2, 4), quarter.then(mirror).map(1.0, 0.0, 4, 2))
    }

    @Test
    fun `inverse undoes the orientation`() {
        for (turns in 0..3) {
            for (mirrored in listOf(false, true)) {
                val orientation = Orientation(turns, mirrored)
                assertEquals(Orientation.Upright, orientation.then(orientation.inverse()), "$orientation")
                val size = orientation.size(4, 2)
                val moved = orientation.map(1.0, 0.5, 4, 2)
                assertEquals(Point(1.0, 0.5), orientation.inverse().map(moved.x, moved.y, size.width, size.height))
            }
        }
    }

    @Test
    fun `each EXIF orientation is the turn and mirror that puts the photo upright`() {
        assertEquals(Orientation.Upright, Orientation.fromExif(1))
        assertEquals(Orientation(0, mirrored = true), Orientation.fromExif(2))
        assertEquals(Orientation(2), Orientation.fromExif(3))
        assertEquals(Orientation(2, mirrored = true), Orientation.fromExif(4))
        assertEquals(Orientation(3, mirrored = true), Orientation.fromExif(5))
        assertEquals(Orientation(1), Orientation.fromExif(6))
        assertEquals(Orientation(1, mirrored = true), Orientation.fromExif(7))
        assertEquals(Orientation(3), Orientation.fromExif(8))
    }

    @Test
    fun `EXIF 5 swaps rows and columns, and 7 swaps them across the other diagonal`() {
        // Transpose: (x, y) becomes (y, x).
        assertEquals(Point(0.5, 3.0), Orientation.fromExif(5).map(3.0, 0.5, 4, 2))
        // Transverse: (x, y) becomes (h - y, w - x).
        assertEquals(Point(1.5, 1.0), Orientation.fromExif(7).map(3.0, 0.5, 4, 2))
    }

    @Test
    fun `an unknown or missing EXIF orientation is taken as upright`() {
        assertEquals(Orientation.Upright, Orientation.fromExif(0))
        assertEquals(Orientation.Upright, Orientation.fromExif(9))
    }
}
