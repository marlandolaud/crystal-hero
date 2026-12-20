package com.crystallistings.app.camera

import android.annotation.SuppressLint
import android.content.Context
import android.util.Range
import androidx.camera.core.DynamicRange
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.video.AudioConfig
import com.crystallistings.domain.VIDEO_FPS
import com.crystallistings.domain.VideoQuality
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import android.content.pm.PackageManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The phone's camera through CameraX. Shots and videos are written to the file they are given and nowhere
 * else: no MediaStore entry, so nothing reaches the gallery or Google Photos. Video is CameraX's own MP4 at
 * the camera's default bitrate for the quality, never re-encoded. Its codecs are the phone's own camcorder
 * choice for that quality: H.264 and AAC on phones (CameraX 1.4 can't be told otherwise; the emulator's
 * profile records AMR-NB sound).
 */
class CameraXCamera(private val context: Context) : ListingCamera {
    private val controller = LifecycleCameraController(context).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        videoCaptureTargetFrameRate = Range(VIDEO_FPS, VIDEO_FPS)
    }

    /** The quality the controller records at; set only when it changes, as setting it restarts the camera. */
    private var recordingQuality: VideoQuality? = null

    override val canFlip: Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT) &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)

    @Composable
    override fun Preview(lens: Lens, flash: Flash, mode: CameraMode, quality: VideoQuality?, modifier: Modifier) {
        val owner = LocalLifecycleOwner.current
        AndroidView(
            factory = {
                PreviewView(it).apply {
                    // A TextureView, not a SurfaceView: it draws inside Compose and keeps the rounded corners.
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    controller = this@CameraXCamera.controller
                }
            },
            modifier,
        )
        DisposableEffect(owner) {
            controller.bindToLifecycle(owner)
            onDispose { controller.unbind() }
        }
        SideEffect {
            controller.cameraSelector = lens.selector()
            controller.imageCaptureFlashMode = when (flash) {
                Flash.Off -> ImageCapture.FLASH_MODE_OFF
                Flash.On -> ImageCapture.FLASH_MODE_ON
                Flash.Auto -> ImageCapture.FLASH_MODE_AUTO
            }
            // One use case at a time: photo and 4K video together are more than many phones can bind.
            controller.setEnabledUseCases(
                when (mode) {
                    CameraMode.Photo -> CameraController.IMAGE_CAPTURE
                    CameraMode.Video -> CameraController.VIDEO_CAPTURE
                },
            )
            if (quality != recordingQuality) {
                recordingQuality = quality
                controller.videoCaptureQualitySelector = if (quality == null) {
                    // Not known yet for this lens (just switched): anything it can do, until it is known.
                    QualitySelector.from(Quality.LOWEST)
                } else {
                    // Exactly the chosen quality: the fallback was already decided, from what the phone supports.
                    QualitySelector.from(quality.toCameraX())
                }
            }
        }
    }

    override suspend fun videoQualities(lens: Lens): Set<VideoQuality> {
        val provider = ProcessCameraProvider.getInstance(context).await()
        val info = lens.selector().filter(provider.availableCameraInfos).firstOrNull() ?: return emptySet()
        // Reads the phone's encoder profiles and codecs: slow on some phones, so off the main thread.
        val supported = withContext(Dispatchers.Default) {
            Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
        }
        return VideoQuality.entries.filter { it.toCameraX() in supported }.toSet()
    }

    @SuppressLint("MissingPermission") // Sound only when the caller has checked the microphone is allowed.
    override suspend fun startRecording(into: File, audio: Boolean): VideoRecording {
        controller.initializationFuture.await()
        val finished = CompletableDeferred<VideoRecordEvent.Finalize>()
        val started = CompletableDeferred<Unit>()
        val recording = controller.startRecording(
            FileOutputOptions.Builder(into).build(),
            if (audio) AudioConfig.create(true) else AudioConfig.AUDIO_DISABLED,
            ContextCompat.getMainExecutor(context),
        ) { event ->
            when (event) {
                is VideoRecordEvent.Start -> started.complete(Unit)
                is VideoRecordEvent.Finalize -> {
                    finished.complete(event)
                    started.completeExceptionally(IOException("Recording ended before it began: ${event.error}"))
                }
            }
        }
        try {
            started.await()
        } catch (e: CancellationException) {
            recording.stop()
            throw e
        }
        return object : VideoRecording {
            override suspend fun stop() {
                recording.stop()
                val end = finished.await()
                if (end.error !in usableEnds) throw IOException("Recording failed: error ${end.error}", end.cause)
            }
        }
    }

    override suspend fun takePhoto(into: File) {
        // CameraX starts up asynchronously; a tap that comes first waits for it rather than failing.
        controller.initializationFuture.await()
        capture(into)
    }

    /** Waits for this future without blocking, then returns its result (or throws its failure). */
    private suspend fun <T> ListenableFuture<T>.await(): T {
        suspendCancellableCoroutine { done -> addListener({ done.resume(Unit) }, ContextCompat.getMainExecutor(context)) }
        return get()
    }

    private suspend fun capture(into: File) = suspendCancellableCoroutine { done ->
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(into).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = done.resume(Unit)
                override fun onError(error: ImageCaptureException) = done.resumeWithException(error)
            },
        )
    }
}

/**
 * How a recording can end and still leave a complete, playable file: stopped, or cut short because the camera
 * went away (the app left the screen), storage filled up, or a size or length limit was reached.
 */
private val usableEnds = setOf(
    VideoRecordEvent.Finalize.ERROR_NONE,
    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
    VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
    VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
)

private fun Lens.selector(): CameraSelector = when (this) {
    Lens.Back -> CameraSelector.DEFAULT_BACK_CAMERA
    Lens.Front -> CameraSelector.DEFAULT_FRONT_CAMERA
}

private fun VideoQuality.toCameraX(): Quality = when (this) {
    VideoQuality.UHD -> Quality.UHD
    VideoQuality.FHD -> Quality.FHD
    VideoQuality.HD -> Quality.HD
}
