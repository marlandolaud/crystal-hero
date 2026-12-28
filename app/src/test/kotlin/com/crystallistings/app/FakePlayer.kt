package com.crystallistings.app

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.crystallistings.app.player.VideoPlayer
import java.io.File

/**
 * Stands in for ExoPlayer, which can't decode on the JVM: a test moves it along with [runTo] and [fail]. Like
 * ExoPlayer, it is only to be told what to do on the main thread.
 */
class FakePlayer(private val length: Long = 24_000, private val shape: Float = 9f / 16f) : VideoPlayer {
    override var playing by mutableStateOf(false)
        private set
    override var failed by mutableStateOf(false)
        private set
    override var duration by mutableStateOf<Long?>(null)
        private set
    override var aspectRatio by mutableStateOf<Float?>(null)
        private set
    override var position = 0L
        private set

    var file: File? = null
        private set
    var released = false
        private set

    @Composable
    override fun Picture(modifier: Modifier) = Box(modifier.testTag("picture"))

    override fun open(file: File, position: Long, play: Boolean) {
        checkMainThread()
        this.file = file
        this.position = position
        duration = length
        aspectRatio = shape
        playing = play
    }

    /** Like ExoPlayer, does nothing at the end: it has to be moved back first. */
    override fun play() {
        checkMainThread()
        if (position < length) playing = true
    }

    override fun pause() {
        checkMainThread()
        playing = false
    }

    override fun seekTo(position: Long) {
        checkMainThread()
        this.position = position
    }

    override fun release() {
        checkMainThread()
        playing = false
        released = true
    }

    private fun checkMainThread() =
        check(Looper.getMainLooper().isCurrentThread) { "On the wrong thread: ${Thread.currentThread().name}" }

    /** Plays on to [millis], stopping if that is the end. */
    fun runTo(millis: Long) {
        check(playing) { "Paused" }
        position = minOf(millis, length)
        if (position == length) playing = false
    }

    /** The file turns out not to play. */
    fun fail() {
        playing = false
        failed = true
    }
}
