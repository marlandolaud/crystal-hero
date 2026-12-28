package com.crystallistings.app.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.crystallistings.app.ListingsViewModel
import com.crystallistings.app.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Plays listing [id]'s video [name] with [player], which is this visit's own: released on leaving. [onClose] goes
 * back to where she opened it. Leaving the app pauses it, and it stays paused; turning the phone, which makes this
 * screen anew, goes on from the same place, playing or paused as it was.
 */
@Composable
fun PlayerRoute(viewModel: ListingsViewModel, id: String, name: String, player: VideoPlayer, onClose: () -> Unit) {
    var position by rememberSaveable { mutableLongStateOf(0L) }
    /** Whether it plays once it is opened: yes, unless she had paused it or left the app. */
    var play by rememberSaveable { mutableStateOf(true) }
    var opened by remember { mutableStateOf(false) }
    val activity = LocalContext.current.findActivity()
    var closed by remember { mutableStateOf(false) }
    var missing by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LaunchedEffect(player, id, name) {
        val file = viewModel.fileOnPhone(id, name)
        // Main thread: the player may only be used there.
        withContext(Dispatchers.Main.immediate) {
            if (file == null) {
                missing = true
            } else {
                player.open(file, position, play)
                opened = true
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (opened) {
            position = player.position
            play = player.playing
        }
        if (activity?.isChangingConfigurations != true) {
            play = false
            player.pause()
        }
    }
    // The time played: followed while it plays, and read once more when it stops.
    LaunchedEffect(player, player.playing) {
        while (player.playing) {
            position = player.position
            delay(POSITION_EVERY)
        }
        if (player.duration != null) position = player.position
    }

    // A long video would otherwise outlast the phone's screen timeout, which pauses it.
    val view = LocalView.current
    DisposableEffect(view, player.playing) {
        view.keepScreenOn = player.playing
        onDispose { view.keepScreenOn = false }
    }

    fun seekTo(millis: Long) {
        position = millis
        player.seekTo(millis)
    }

    PlayerScreen(
        state = PlayerState(
            failed = missing || player.failed,
            playing = player.playing,
            position = position,
            duration = player.duration,
            aspectRatio = player.aspectRatio,
        ),
        onPlayOrPause = {
            if (player.playing) {
                player.pause()
            } else {
                if (player.position >= (player.duration ?: Long.MAX_VALUE)) seekTo(0)
                player.play()
            }
        },
        onSeek = ::seekTo,
        onClose = {
            // Still on screen while it fades out: a second tap would close the screen beneath too.
            if (!closed) {
                closed = true
                onClose()
            }
        },
        picture = { player.Picture(it) },
    )
}

private const val POSITION_EVERY = 200L
