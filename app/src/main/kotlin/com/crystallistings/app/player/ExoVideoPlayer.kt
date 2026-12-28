package com.crystallistings.app.player

import android.content.Context
import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/** Plays videos with ExoPlayer, which only reads the file. */
class ExoVideoPlayer(context: Context) : VideoPlayer {
    private val player = ExoPlayer.Builder(context.applicationContext).build()

    override var playing by mutableStateOf(false)
        private set
    override var failed by mutableStateOf(false)
        private set
    override var duration by mutableStateOf<Long?>(null)
        private set
    override var aspectRatio by mutableStateOf<Float?>(null)
        private set

    /** Moved to the very end, ExoPlayer settles just short of it: that counts as the end. */
    override val position: Long
        get() {
            val length = duration ?: return player.currentPosition
            val atEnd = player.playbackState == Player.STATE_ENDED || player.currentPosition >= length - 1
            return if (atEnd) length else player.currentPosition
        }

    init {
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player.duration != C.TIME_UNSET) duration = player.duration
                // Paused, so that moving it back from the end doesn't set it going.
                if (playbackState == Player.STATE_ENDED) player.pause()
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    aspectRatio = size.width * size.pixelWidthHeightRatio / size.height
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                // Without a picture this phone can show, ExoPlayer would play on over black.
                if (!tracks.isEmpty && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO, true)) fail()
            }

            override fun onPlayerError(error: PlaybackException) = fail()
        })
    }

    private fun fail() {
        failed = true
        player.pause()
    }

    // A TextureView, not a SurfaceView: it draws inside Compose, so it moves with the screen.
    @Composable
    override fun Picture(modifier: Modifier) = AndroidView(
        factory = { TextureView(it).also(player::setVideoTextureView) },
        modifier = modifier,
    )

    override fun open(file: File, position: Long, play: Boolean) {
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)), position)
        player.playWhenReady = play
        player.prepare()
    }

    override fun play() = player.play()

    override fun pause() = player.pause()

    override fun seekTo(position: Long) = player.seekTo(position)

    override fun release() = player.release()
}
