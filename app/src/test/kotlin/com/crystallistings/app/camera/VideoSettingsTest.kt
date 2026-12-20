package com.crystallistings.app.camera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.VideoQuality
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoSettingsTest {

    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test-camera", Context.MODE_PRIVATE)

    @Test
    fun videoRecordsAt1080pUntilSheChooses4K() {
        assertEquals(VideoQuality.FHD, VideoSettings(prefs).quality)
    }

    @Test
    fun theChosenQualityIsKeptForNextTime() {
        VideoSettings(prefs).quality = VideoQuality.UHD

        assertEquals(VideoQuality.UHD, VideoSettings(prefs).quality)
    }

    @Test
    fun anUnknownStoredQualityMeansTheDefault() {
        prefs.edit().putString("video_quality", "8K").commit()

        assertEquals(VideoQuality.FHD, VideoSettings(prefs).quality)
    }
}
