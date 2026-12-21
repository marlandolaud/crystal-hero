package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** What the listing's files are offered to other apps as, through Android's share sheet. */
class ShareSheetTest {

    @Test
    fun `photos alone are shared as images`() {
        assertEquals("image/jpeg", shareMimeType(listOf("001.jpg", "002.jpg")))
    }

    @Test
    fun `videos alone are shared as videos`() {
        assertEquals("video/mp4", shareMimeType(listOf("003.mp4")))
    }

    @Test
    fun `photos and videos together are shared as any media`() {
        assertEquals("*/*", shareMimeType(listOf("001.jpg", "002.mp4")))
    }

    @Test
    fun `a video's extension is matched whatever its case`() {
        assertEquals("video/mp4", shareMimeType(listOf("003.MP4")))
    }

    @Test
    fun `a listing with photos can be shared, on the phone or brought back from the share`() {
        assertNull(whyNoShare(files = 1))
    }

    @Test
    fun `a listing with no photos can't be shared, and says to take some`() {
        assertEquals("Take photos to share them", whyNoShare(files = 0))
    }
}
