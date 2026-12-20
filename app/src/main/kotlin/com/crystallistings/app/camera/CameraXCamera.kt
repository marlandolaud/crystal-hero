package com.crystallistings.app.camera

import android.content.Context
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
 * The phone's camera through CameraX. Shots are written to the file they are given and nowhere else:
 * no MediaStore entry, so nothing reaches the gallery or Google Photos.
 */
class CameraXCamera(private val context: Context) : ListingCamera {
    private val controller = LifecycleCameraController(context).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE)
    }

    override val canFlip: Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT) &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)

    @Composable
    override fun Preview(lens: Lens, flash: Flash, modifier: Modifier) {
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
            controller.cameraSelector = when (lens) {
                Lens.Back -> CameraSelector.DEFAULT_BACK_CAMERA
                Lens.Front -> CameraSelector.DEFAULT_FRONT_CAMERA
            }
            controller.imageCaptureFlashMode = when (flash) {
                Flash.Off -> ImageCapture.FLASH_MODE_OFF
                Flash.On -> ImageCapture.FLASH_MODE_ON
                Flash.Auto -> ImageCapture.FLASH_MODE_AUTO
            }
        }
    }

    override suspend fun takePhoto(into: File) {
        // CameraX starts up asynchronously; a tap that comes first waits for it rather than failing.
        val ready = controller.initializationFuture
        suspendCancellableCoroutine { started ->
            ready.addListener({ started.resume(Unit) }, ContextCompat.getMainExecutor(context))
        }
        ready.get()
        capture(into)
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
