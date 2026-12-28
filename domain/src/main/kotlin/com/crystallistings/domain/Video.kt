package com.crystallistings.domain

/** Videos are recorded at this frame rate. */
const val VIDEO_FPS = 30

/**
 * A video recording quality, best first. The setting is 1080p ([FHD], the default) or 4K ([UHD]); the
 * camera falls back down this list only when the phone can't record the one asked for.
 */
enum class VideoQuality(resolution: String) {
    UHD("4K"),
    FHD("1080p"),
    HD("720p"),
    ;

    /** What the camera shows before recording, e.g. "1080p · 30 fps". */
    val label = "$resolution · $VIDEO_FPS fps"

    /** The other setting: 1080p ↔ 4K. */
    fun otherSetting(): VideoQuality = if (this == UHD) FHD else UHD

    companion object {
        val DEFAULT = FHD
    }
}

/** The quality to record at: [setting] if the phone [supported] it, else the next one down; null if none. */
fun chooseVideoQuality(setting: VideoQuality, supported: Set<VideoQuality>): VideoQuality? =
    VideoQuality.entries.drop(setting.ordinal).firstOrNull { it in supported }

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** A video's length as the grid shows it: 0:24, 1:05, 1:02:03. Any clip at all is at least 0:01. */
fun formatDuration(millis: Long): String {
    val rounded = (millis + MILLIS_PER_SECOND / 2) / MILLIS_PER_SECOND
    val seconds = if (millis > 0) maxOf(rounded, 1) else rounded
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val secs = seconds % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, secs) else "%d:%02d".format(minutes, secs)
}

/**
 * How much of a video has played, as the player shows it beside [formatDuration]: the whole seconds of [position],
 * or all of it at the end.
 */
fun formatElapsed(position: Long, duration: Long): String =
    formatDuration(if (position >= duration) duration else position / MILLIS_PER_SECOND * MILLIS_PER_SECOND)

/** Whether the listing file [name] is a video (an MP4) rather than a photo. */
fun isVideo(name: String): Boolean = name.endsWith(".${Shot.Video.extension}", ignoreCase = true)
