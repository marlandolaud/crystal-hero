package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** How video is recorded: which quality the camera uses, and how it is described. */
class VideoTest {

    private val all = setOf(VideoQuality.UHD, VideoQuality.FHD, VideoQuality.HD)

    @Test
    fun `the default setting records 1080p`() {
        assertEquals(VideoQuality.FHD, VideoQuality.DEFAULT)
        assertEquals(VideoQuality.FHD, chooseVideoQuality(VideoQuality.DEFAULT, all))
    }

    @Test
    fun `the 4K setting records 4K when the phone can`() {
        assertEquals(VideoQuality.UHD, chooseVideoQuality(VideoQuality.UHD, all))
    }

    @Test
    fun `the 4K setting falls back to 1080p, then 720p`() {
        assertEquals(VideoQuality.FHD, chooseVideoQuality(VideoQuality.UHD, setOf(VideoQuality.FHD, VideoQuality.HD)))
        assertEquals(VideoQuality.HD, chooseVideoQuality(VideoQuality.UHD, setOf(VideoQuality.HD)))
    }

    @Test
    fun `the 1080p setting never goes up to 4K`() {
        assertEquals(VideoQuality.HD, chooseVideoQuality(VideoQuality.FHD, setOf(VideoQuality.UHD, VideoQuality.HD)))
    }

    @Test
    fun `no quality when the phone can do none of them`() {
        assertNull(chooseVideoQuality(VideoQuality.UHD, emptySet()))
    }

    @Test
    fun `the label says the quality and frame rate`() {
        assertEquals("4K · 30 fps", VideoQuality.UHD.label)
        assertEquals("1080p · 30 fps", VideoQuality.FHD.label)
        assertEquals("720p · 30 fps", VideoQuality.HD.label)
    }

    @Test
    fun `the setting switches between 1080p and 4K`() {
        assertEquals(VideoQuality.UHD, VideoQuality.FHD.otherSetting())
        assertEquals(VideoQuality.FHD, VideoQuality.UHD.otherSetting())
    }

    @Test
    fun `videos record at 30 fps`() {
        assertEquals(30, VIDEO_FPS)
    }

    @Test
    fun `durations read as minutes and seconds`() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:24", formatDuration(24_000))
        assertEquals("1:05", formatDuration(65_000))
        assertEquals("10:00", formatDuration(600_000))
        assertEquals("1:02:03", formatDuration(3_723_000))
    }

    @Test
    fun `durations round to the nearest second`() {
        assertEquals("0:24", formatDuration(24_499))
        assertEquals("0:25", formatDuration(24_500))
    }

    @Test
    fun `a clip under half a second still shows as a second`() {
        assertEquals("0:01", formatDuration(1))
    }

    @Test
    fun `a video is an mp4 file`() {
        assertEquals(true, isVideo("06.mp4"))
        assertEquals(true, isVideo("06.MP4"))
        assertEquals(false, isVideo("06.jpg"))
    }

    @Test
    fun `the time played counts whole seconds`() {
        assertEquals("0:00", formatElapsed(0, 24_000))
        assertEquals("0:00", formatElapsed(999, 24_000))
        assertEquals("0:01", formatElapsed(1_000, 24_000))
        assertEquals("1:05", formatElapsed(65_900, 90_000))
    }

    @Test
    fun `at the end the time played is the whole length, as the total shows it`() {
        assertEquals("0:25", formatElapsed(24_700, 24_700))
        assertEquals("0:01", formatElapsed(300, 300))
        assertEquals("0:24", formatElapsed(24_699, 24_700))
        assertEquals("0:25", formatElapsed(24_900, 24_700))
    }
}
