package com.crystallistings.app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.crystallistings.app.camera.CameraMode
import com.crystallistings.app.camera.Flash
import com.crystallistings.app.camera.Lens
import com.crystallistings.app.camera.ListingCamera
import com.crystallistings.app.camera.VideoRecording
import com.crystallistings.domain.VideoQuality
import kotlinx.coroutines.CompletableDeferred
import java.io.File

/**
 * Stands in for CameraX, which can't run on the JVM: each shot writes [bytes] into the file it is given, and
 * each video writes [videoBytes] when it is stopped.
 */
class FakeCamera(
    var bytes: ByteArray = byteArrayOf(-1, -40, -1, -39),
    override val canFlip: Boolean = true,
) : ListingCamera {
    val shots = mutableListOf<Settings>()
    var fails = false

    /** What the phone can record, per lens. */
    var qualities: Set<VideoQuality> = VideoQuality.entries.toSet()
    var videoBytes = byteArrayOf(0, 0, 0, 24, 102, 116, 121, 112)
    val videos = mutableListOf<Recorded>()
    var recordingFails = false
    var recordingWontStart = false

    /** While set, a stopped recording isn't finished saving until this is completed. */
    var saving: CompletableDeferred<Unit>? = null

    /** Recordings started and not yet stopped. */
    var recording = 0
        private set

    data class Settings(val lens: Lens, val flash: Flash)

    data class Recorded(val lens: Lens, val quality: VideoQuality?)

    private var lens = Lens.Back
    private var flash = Flash.Off

    /** What the preview was last set to. */
    var mode = CameraMode.Photo
        private set
    var quality: VideoQuality? = null
        private set

    @Composable
    override fun Preview(lens: Lens, flash: Flash, mode: CameraMode, quality: VideoQuality?, modifier: Modifier) {
        this.lens = lens
        this.flash = flash
        this.mode = mode
        this.quality = quality
        Box(modifier)
    }

    override suspend fun takePhoto(into: File) {
        if (fails) error("The camera is busy")
        into.writeBytes(bytes)
        shots += Settings(lens, flash)
    }

    override suspend fun videoQualities(lens: Lens): Set<VideoQuality> = qualities

    override suspend fun startRecording(into: File): VideoRecording {
        if (recordingWontStart) error("The camera is busy")
        recording++
        return object : VideoRecording {
            override suspend fun stop() {
                saving?.await()
                recording--
                if (recordingFails) {
                    into.writeBytes(byteArrayOf(1))
                    error("No valid data")
                }
                into.writeBytes(videoBytes)
                videos += Recorded(lens, quality)
            }
        }
    }
}
