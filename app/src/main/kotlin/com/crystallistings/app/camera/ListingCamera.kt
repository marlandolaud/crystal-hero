package com.crystallistings.app.camera

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

/** The in-app camera: a live preview, and shots written straight into a file. CameraX on a phone. */
interface ListingCamera {
    /** The phone has both a back and a front camera to switch between. */
    val canFlip: Boolean

    /** The live preview, through [lens], with [flash] set for the next shot. */
    @Composable
    fun Preview(lens: Lens, flash: Flash, modifier: Modifier)

    /** Takes one photo into [into], returning once it is written; throws if it couldn't be taken. */
    suspend fun takePhoto(into: File)
}
