package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The crop editor's state: the crop box over the photo as she sees it, the aspect presets, the handles, Rotate,
 * Flip and Reset, and what Save applies to the file. Mostly worked on a 4000×3000 photo.
 */
class CropEditTest {

    private val photo = CropEdit.of(4000, 3000)

    @Test
    fun `a new edit shows the whole photo, unedited`() {
        assertEquals(Size(4000, 3000), photo.shown)
        assertEquals(Box(0.0, 0.0, 4000.0, 3000.0), photo.crop)
        assertEquals(AspectPreset.Free, photo.preset)
        assertFalse(photo.edited)
    }

    @Test
    fun `a photo saved sideways (EXIF 6) is shown upright, and that alone is not an edit`() {
        val sideways = CropEdit.of(4000, 3000, Orientation.fromExif(6))
        assertEquals(Size(3000, 4000), sideways.shown)
        assertEquals(Box(0.0, 0.0, 3000.0, 4000.0), sideways.crop)
        assertFalse(sideways.edited)
    }

    @Test
    fun `each preset makes the crop box the largest of its shape, centred on the photo`() {
        assertEquals(Box(500.0, 0.0, 3500.0, 3000.0), photo.withPreset(AspectPreset.Square).crop)
        assertEquals(Box(800.0, 0.0, 3200.0, 3000.0), photo.withPreset(AspectPreset.Portrait).crop)
        assertEquals(Box(875.0, 0.0, 3125.0, 3000.0), photo.withPreset(AspectPreset.Classic).crop)
        assertEquals(AspectPreset.Portrait, photo.withPreset(AspectPreset.Portrait).preset)
        assertTrue(photo.withPreset(AspectPreset.Square).edited)
    }

    @Test
    fun `on a tall photo a preset fills the width`() {
        val tall = CropEdit.of(3000, 4000)
        assertEquals(Box(0.0, 500.0, 3000.0, 3500.0), tall.withPreset(AspectPreset.Square).crop)
        assertEquals(Box(0.0, 125.0, 3000.0, 3875.0), tall.withPreset(AspectPreset.Portrait).crop)
        assertEquals(Box(0.0, 0.0, 3000.0, 4000.0), tall.withPreset(AspectPreset.Classic).crop)
    }

    @Test
    fun `Free keeps the crop box as it is`() {
        val free = photo.withPreset(AspectPreset.Square).withPreset(AspectPreset.Free)
        assertEquals(Box(500.0, 0.0, 3500.0, 3000.0), free.crop)
        assertEquals(AspectPreset.Free, free.preset)
    }

    private val square = photo.withPreset(AspectPreset.Square) // Box(500, 0, 3500, 3000)

    @Test
    fun `dragging inside the box moves it, and it stays on the photo`() {
        assertEquals(Box(700.0, 0.0, 3700.0, 3000.0), square.moveBy(200.0, 0.0).crop)
        assertEquals(Box(1000.0, 0.0, 4000.0, 3000.0), square.moveBy(1000.0, 50.0).crop)
        assertEquals(Box(0.0, 0.0, 3000.0, 3000.0), square.moveBy(-9999.0, -50.0).crop)
        val small = photo.dragCorner(Corner.BottomRight, -2000.0, -2000.0) // Box(0, 0, 2000, 1000)
        assertEquals(Box(100.0, 200.0, 2100.0, 1200.0), small.moveBy(100.0, 200.0).crop)
        assertEquals(Box(2000.0, 2000.0, 4000.0, 3000.0), small.moveBy(9999.0, 9999.0).crop)
    }

    @Test
    fun `with Free, a corner handle follows the finger on its own`() {
        assertEquals(Box(400.0, 300.0, 4000.0, 3000.0), photo.dragCorner(Corner.TopLeft, 400.0, 300.0).crop)
        assertEquals(Box(0.0, 200.0, 3900.0, 3000.0), photo.dragCorner(Corner.TopRight, -100.0, 200.0).crop)
        assertEquals(Box(100.0, 0.0, 4000.0, 2800.0), photo.dragCorner(Corner.BottomLeft, 100.0, -200.0).crop)
        assertEquals(Box(0.0, 0.0, 3000.0, 2500.0), photo.dragCorner(Corner.BottomRight, -1000.0, -500.0).crop)
        assertTrue(photo.dragCorner(Corner.TopLeft, 1.0, 0.0).edited)
    }

    @Test
    fun `a box away from the edges moves and grows only as far as the photo goes`() {
        val middle = photo.dragCorner(Corner.TopLeft, 500.0, 500.0).dragCorner(Corner.BottomRight, -2500.0, -1500.0)
        assertEquals(Box(500.0, 500.0, 1500.0, 1500.0), middle.crop)
        assertEquals(Box(500.0, 2000.0, 1500.0, 3000.0), middle.moveBy(0.0, 9999.0).crop)
        assertEquals(Box(3000.0, 500.0, 4000.0, 1500.0), middle.moveBy(9999.0, 0.0).crop)
        assertEquals(Box(500.0, 500.0, 4000.0, 3000.0), middle.dragCorner(Corner.BottomRight, 9999.0, 9999.0).crop)
        assertEquals(Box(0.0, 0.0, 1500.0, 1500.0), middle.dragCorner(Corner.TopLeft, -9999.0, -9999.0).crop)
    }

    @Test
    fun `the presets are labelled as on the editor`() {
        assertEquals(listOf("Free", "1:1", "4:5", "3:4"), AspectPreset.entries.map { it.label })
    }

    @Test
    fun `a corner handle stops at the edge of the photo`() {
        assertEquals(Box(0.0, 0.0, 4000.0, 3000.0), photo.dragCorner(Corner.TopLeft, -50.0, -50.0).crop)
        val cropped = photo.dragCorner(Corner.BottomRight, -1000.0, -1000.0)
        assertEquals(Box(0.0, 0.0, 4000.0, 3000.0), cropped.dragCorner(Corner.BottomRight, 5000.0, 5000.0).crop)
    }

    @Test
    fun `the box never gets smaller than a tenth of the photo's shorter side`() {
        assertEquals(Box(3700.0, 2700.0, 4000.0, 3000.0), photo.dragCorner(Corner.TopLeft, 9999.0, 9999.0).crop)
        assertEquals(Box(0.0, 0.0, 300.0, 300.0), photo.dragCorner(Corner.BottomRight, -9999.0, -9999.0).crop)
    }

    @Test
    fun `with a preset, a corner handle keeps the box's shape, following the side the finger moved more`() {
        // The width moved 1000, the height 400: the width wins, and the opposite corner stays put.
        assertEquals(Box(500.0, 0.0, 2500.0, 2000.0), square.dragCorner(Corner.BottomRight, -1000.0, -400.0).crop)
        assertEquals(Box(1100.0, 600.0, 3500.0, 3000.0), square.dragCorner(Corner.TopLeft, 300.0, 600.0).crop)
        // Along one side only, it still follows: in, and back out.
        assertEquals(Box(500.0, 0.0, 3000.0, 2500.0), square.dragCorner(Corner.BottomRight, -500.0, 0.0).crop)
        assertEquals(Box(1000.0, 500.0, 3500.0, 3000.0), square.dragCorner(Corner.TopLeft, 0.0, 500.0).crop)
        val portrait = photo.withPreset(AspectPreset.Portrait) // Box(800, 0, 3200, 3000)
        assertEquals(Box(800.0, 500.0, 2800.0, 3000.0), portrait.dragCorner(Corner.TopRight, -400.0, 500.0).crop)
        assertEquals(Box(1200.0, 0.0, 3200.0, 2500.0), portrait.dragCorner(Corner.BottomLeft, 400.0, -500.0).crop)
        // Moves are compared at the box's shape: 450 across beats 500 down, which is only 400 across at 4:5.
        assertEquals(Box(800.0, 0.0, 2750.0, 2437.5), portrait.dragCorner(Corner.BottomRight, -450.0, -500.0).crop)
        // Height alone: the width follows at 4:5.
        assertEquals(Box(800.0, 500.0, 2800.0, 3000.0), portrait.dragCorner(Corner.TopRight, 0.0, 500.0).crop)
        // A tie goes to the width.
        assertEquals(Box(800.0, 0.0, 2800.0, 2500.0), portrait.dragCorner(Corner.BottomRight, -400.0, 500.0).crop)
    }

    @Test
    fun `with a preset, the box stops growing at the edge of the photo and keeps its shape`() {
        assertEquals(Box(500.0, 0.0, 3500.0, 3000.0), square.dragCorner(Corner.BottomRight, 500.0, 500.0).crop)
        assertEquals(Box(500.0, 0.0, 3500.0, 3000.0), square.dragCorner(Corner.TopLeft, -500.0, -500.0).crop)
        val portrait = photo.withPreset(AspectPreset.Portrait)
        val box = portrait.dragCorner(Corner.TopLeft, 9999.0, -9999.0).crop
        assertEquals(Box(800.0, 0.0, 3200.0, 3000.0), portrait.dragCorner(Corner.TopLeft, -9999.0, -9999.0).crop)
        assertEquals(4.0 / 5, box.width / box.height, 1e-9)
    }

    @Test
    fun `with a preset, the box shrinks no further than the smallest box of its shape`() {
        assertEquals(Box(500.0, 0.0, 800.0, 300.0), square.dragCorner(Corner.BottomRight, -5000.0, -5000.0).crop)
        val portrait = photo.withPreset(AspectPreset.Portrait)
        assertEquals(Box(2900.0, 2625.0, 3200.0, 3000.0), portrait.dragCorner(Corner.TopLeft, 5000.0, 5000.0).crop)
    }

    private val cropped = photo.dragCorner(Corner.BottomRight, -1000.0, -500.0) // Box(0, 0, 3000, 2500)

    @Test
    fun `Rotate turns the photo a quarter turn anticlockwise, the crop box with it`() {
        val turned = cropped.rotated()
        assertEquals(Size(3000, 4000), turned.shown)
        assertEquals(Box(0.0, 1000.0, 2500.0, 4000.0), turned.crop)
        assertEquals(Orientation(3), turned.orientation)
        assertTrue(photo.rotated().edited)
    }

    @Test
    fun `four turns are back where she started`() {
        assertFalse(photo.rotated().rotated().rotated().rotated().edited)
        assertEquals(Box(0.0, 0.0, 3000.0, 2500.0), cropped.rotated().rotated().rotated().rotated().crop)
    }

    @Test
    fun `with a preset, Rotate fits the box of that shape to the turned photo`() {
        val turned = photo.withPreset(AspectPreset.Portrait).rotated()
        assertEquals(Box(0.0, 125.0, 3000.0, 3875.0), turned.crop)
        assertEquals(AspectPreset.Portrait, turned.preset)
    }

    @Test
    fun `Flip mirrors the photo left to right, the crop box with it`() {
        val flipped = cropped.flipped()
        assertEquals(Box(1000.0, 0.0, 4000.0, 2500.0), flipped.crop)
        assertEquals(Orientation(mirrored = true), flipped.orientation)
        assertEquals(Size(4000, 3000), flipped.shown)
        assertTrue(photo.flipped().edited)
        assertFalse(photo.flipped().flipped().edited)
    }

    @Test
    fun `Flip on a turned photo still mirrors it left to right as she sees it`() {
        val turned = cropped.rotated() // Box(0, 1000, 2500, 4000) on 3000×4000
        assertEquals(Box(500.0, 1000.0, 3000.0, 4000.0), turned.flipped().crop)
    }

    @Test
    fun `Reset goes back to the photo as it was, uncropped and Free`() {
        val reset = cropped.withPreset(AspectPreset.Square).rotated().flipped().reset()
        assertEquals(Orientation.Upright, reset.orientation)
        assertEquals(Box(0.0, 0.0, 4000.0, 3000.0), reset.crop)
        assertEquals(AspectPreset.Free, reset.preset)
        assertFalse(reset.edited)
    }

    @Test
    fun `Reset keeps a photo saved sideways upright`() {
        val sideways = CropEdit.of(4000, 3000, Orientation.fromExif(6))
        val reset = sideways.rotated().dragCorner(Corner.TopLeft, 100.0, 100.0).reset()
        assertEquals(Orientation(1), reset.orientation)
        assertEquals(Box(0.0, 0.0, 3000.0, 4000.0), reset.crop)
        assertFalse(reset.edited)
    }

    @Test
    fun `Save cuts the crop box out of the file's pixels, then orients it`() {
        assertEquals(Cut(PixelBox(0, 0, 3000, 2500), Orientation.Upright), cropped.cut())
        assertEquals(Cut(PixelBox(0, 0, 4000, 3000), Orientation(3)), photo.rotated().cut())
        // Mirrored, the left of what she sees is the right of the file.
        val flipped = photo.flipped().dragCorner(Corner.BottomRight, -3000.0, 0.0)
        assertEquals(Cut(PixelBox(3000, 0, 4000, 3000), Orientation(mirrored = true)), flipped.cut())
    }

    @Test
    fun `Save on a photo saved sideways cuts from the file as it is stored`() {
        val sideways = CropEdit.of(4000, 3000, Orientation.fromExif(6)) // shown 3000×4000
        // The top band of the upright photo is the left band of the file, turned clockwise.
        val top = sideways.dragCorner(Corner.BottomRight, 0.0, -3000.0)
        assertEquals(Cut(PixelBox(0, 0, 1000, 3000), Orientation(1)), top.cut())
    }

    @Test
    fun `the cut is rounded to whole pixels inside the file`() {
        val odd = CropEdit.of(1000, 999).withPreset(AspectPreset.Square) // Box(0.5, 0, 999.5, 999)
        val source = odd.cut().source
        assertEquals(PixelBox(1, 0, 1000, 999), source)
        // As the saving code reads it.
        assertEquals(listOf(1, 0, 1000, 999), listOf(source.left, source.top, source.right, source.bottom))
        val tall = CropEdit.of(999, 1000).withPreset(AspectPreset.Square).cut().source // Box(0, 0.5, 999, 999.5)
        assertEquals(listOf(0, 1, 999, 1000), listOf(tall.left, tall.top, tall.right, tall.bottom))
    }
}
