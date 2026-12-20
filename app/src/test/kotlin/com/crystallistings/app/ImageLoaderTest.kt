package com.crystallistings.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageLoaderTest {

    @Test
    fun thumbnailsCanBeDrawnFromVideos() {
        val app = ApplicationProvider.getApplicationContext<CrystalApplication>()

        val loader = (app as ImageLoaderFactory).newImageLoader()

        assertTrue(loader.components.decoderFactories.any { it is VideoFrameDecoder.Factory })
    }
}
