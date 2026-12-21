package com.crystallistings.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which grid cell a finger is over while dragging: 4 columns of 100 px squares with 10 px gaps (430 px wide). */
class PhotoGridGeometryTest {

    private fun at(x: Float, y: Float, count: Int = 10) =
        gridIndexAt(x, y, width = 430f, gap = 10f, columns = 4, count = count)

    @Test
    fun aPointInsideACellIsThatCell() {
        assertEquals(0, at(50f, 50f))
        assertEquals(1, at(150f, 50f))
        assertEquals(3, at(400f, 99f))
        assertEquals(4, at(5f, 115f))
        assertEquals(6, at(250f, 150f))
    }

    @Test
    fun aGapBelongsToTheCellBeforeIt() {
        assertEquals(0, at(105f, 50f))
        assertEquals(0, at(50f, 105f))
    }

    @Test
    fun aPointOutsideTheGridIsTheNearestCell() {
        assertEquals(0, at(-40f, -40f))
        assertEquals(3, at(900f, 10f))
        assertEquals(4, at(-5f, 150f))
    }

    @Test
    fun aPointPastTheLastPhotoIsTheLastPhoto() {
        assertEquals(5, at(350f, 150f, count = 6))
        assertEquals(5, at(50f, 900f, count = 6))
    }

    private fun tile(x: Float, y: Float, count: Int = 6) =
        tileAt(x, y, width = 430f, gap = 10f, columns = 4, count = count)

    @Test
    fun aTileIsOnlyWhereThereIsAPhoto() {
        assertEquals(0, tile(50f, 50f))
        assertEquals(5, tile(150f, 150f))
        assertEquals(null, tile(250f, 150f))
        assertEquals(null, tile(50f, 250f))
    }

    @Test
    fun aGapOrAPointOffTheGridIsNoTile() {
        assertEquals(null, tile(105f, 50f))
        assertEquals(null, tile(50f, 105f))
        assertEquals(null, tile(-5f, 50f))
        assertEquals(null, tile(50f, -5f))
        assertEquals(null, tile(435f, 50f))
    }
}
