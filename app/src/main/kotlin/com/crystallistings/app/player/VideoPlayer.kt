package com.crystallistings.app.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.io.File

/** Plays one video file, without ever changing it. ExoPlayer on a phone. Its properties are for the main thread. */
interface VideoPlayer {
    /** Playing, or about to once it has loaded; false when paused, at the end, or [failed]. Compose state. */
    val playing: Boolean

    /** The file couldn't be played. Compose state. */
    val failed: Boolean

    /** How long the video runs, in milliseconds; null until known. Compose state. */
    val duration: Long?

    /** The picture's width over its height, the right way up; null until known. Compose state. */
    val aspectRatio: Float?

    /** How far it has got, in milliseconds; [duration] at the end. Not Compose state: ask again as it plays. */
    val position: Long

    /** The moving picture, filling [modifier]: give it the shape of [aspectRatio]. */
    @Composable
    fun Picture(modifier: Modifier)

    /** Loads [file], to start from [position], playing at once if [play]. */
    fun open(file: File, position: Long, play: Boolean)

    fun play()

    fun pause()

    fun seekTo(position: Long)

    /** Stops for good, letting go of the file and the phone's decoder. */
    fun release()
}
