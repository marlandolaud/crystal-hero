package com.crystallistings.app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.crystallistings.app.camera.Flash
import com.crystallistings.app.camera.Lens
import com.crystallistings.app.camera.ListingCamera
import java.io.File

/** Stands in for CameraX, which can't run on the JVM: each shot writes [bytes] into the file it is given. */
class FakeCamera(
    private val bytes: ByteArray = byteArrayOf(-1, -40, -1, -39),
    override val canFlip: Boolean = true,
) : ListingCamera {
    val shots = mutableListOf<Settings>()
    var fails = false

    data class Settings(val lens: Lens, val flash: Flash)

    private var lens = Lens.Back
    private var flash = Flash.Off

    @Composable
    override fun Preview(lens: Lens, flash: Flash, modifier: Modifier) {
        this.lens = lens
        this.flash = flash
        Box(modifier)
    }

    override suspend fun takePhoto(into: File) {
        if (fails) error("The camera is busy")
        into.writeBytes(bytes)
        shots += Settings(lens, flash)
    }
}
