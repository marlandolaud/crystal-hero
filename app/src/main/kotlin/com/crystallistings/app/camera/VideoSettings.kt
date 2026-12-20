package com.crystallistings.app.camera

import android.content.SharedPreferences
import com.crystallistings.domain.VideoQuality

private const val QUALITY = "video_quality"

/** The video quality setting (1080p or 4K), kept between visits to the camera. */
class VideoSettings(private val prefs: SharedPreferences) {
    var quality: VideoQuality
        get() = VideoQuality.entries.firstOrNull { it.name == prefs.getString(QUALITY, null) } ?: VideoQuality.DEFAULT
        set(value) {
            prefs.edit().putString(QUALITY, value.name).apply()
        }
}
