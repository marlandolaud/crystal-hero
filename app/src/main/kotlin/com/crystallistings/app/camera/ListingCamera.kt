package com.crystallistings.app.camera

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.crystallistings.domain.VideoQuality
import java.io.File

/** Which way the camera faces. */
enum class Lens { Back, Front }

/** The flash setting; tapping the flash button steps Off → On → Auto → Off. */
enum class Flash(val label: String) {
    Off("Flash off"),
    On("Flash on"),
    Auto("Flash auto"),
    ;

    fun next(): Flash = entries[(ordinal + 1) % entries.size]
}

/** What the shutter takes: photos, or video. */
enum class CameraMode { Photo, Video }

/** A video being recorded. */
interface VideoRecording {
    /** Stops recording, returning once the file is complete; throws if it holds no usable video. */
    suspend fun stop()
}

/** The in-app camera: a live preview, and shots written straight into a file. CameraX on a phone. */
interface ListingCamera {
    /** The phone has both a back and a front camera to switch between. */
    val canFlip: Boolean

    /**
     * The live preview, through [lens], ready to take photos with [flash] or, in [CameraMode.Video], to record
     * at exactly [quality] (null: not known yet).
     */
    @Composable
    fun Preview(lens: Lens, flash: Flash, mode: CameraMode, quality: VideoQuality?, modifier: Modifier)

    /** Takes one photo into [into], returning once it is written; throws if it couldn't be taken. */
    suspend fun takePhoto(into: File)

    /** The video qualities the [lens] camera can record. */
    suspend fun videoQualities(lens: Lens): Set<VideoQuality>

    /**
     * Starts recording video into [into] (MP4: H.264, with AAC sound if [audio]), returning once it has begun;
     * throws if it couldn't start.
     */
    suspend fun startRecording(into: File, audio: Boolean): VideoRecording
}
