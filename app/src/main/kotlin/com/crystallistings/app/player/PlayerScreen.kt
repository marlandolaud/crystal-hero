package com.crystallistings.app.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.formatDuration
import com.crystallistings.domain.formatElapsed

/** What the player screen shows. Times are in milliseconds; what isn't known yet is null. */
data class PlayerState(
    /** The video can't be played. */
    val failed: Boolean,
    val playing: Boolean,
    val position: Long,
    val duration: Long?,
    /** The picture's width over its height. */
    val aspectRatio: Float?,
)

/**
 * A video full screen on black, whole: [picture] in its own shape, with play or pause, a seek bar and its times
 * beneath rather than over it. If it can't be played, it says so instead. The ✕ closes it ([onClose]), as Back does.
 */
@Composable
fun PlayerScreen(
    state: PlayerState,
    onPlayOrPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    picture: @Composable (Modifier) -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        if (state.failed) {
            Text("Couldn't play this video", Modifier.align(Alignment.Center), color = Color.White, fontSize = 16.sp)
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = "Video" },
                    contentAlignment = Alignment.Center,
                ) {
                    picture(state.aspectRatio?.let { Modifier.aspectRatio(it) } ?: Modifier.fillMaxSize())
                }
                Controls(state, onPlayOrPause, onSeek)
            }
        }
        IconButton(
            onClick = onClose,
            colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White),
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close video")
        }
    }
}

@Composable
private fun Controls(state: PlayerState, onPlayOrPause: () -> Unit, onSeek: (Long) -> Unit) {
    val elapsed = formatElapsed(state.position, state.duration ?: Long.MAX_VALUE)
    val total = state.duration?.let(::formatDuration).orEmpty()
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPlayOrPause) {
            Icon(
                if (state.playing) PauseIcon else Icons.Filled.PlayArrow,
                contentDescription = if (state.playing) "Pause" else "Play",
                tint = Color.White,
            )
        }
        Text(elapsed, color = Color.White, fontSize = 13.sp)
        Slider(
            value = state.position.toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            // Until its length is known there is nowhere to move it to.
            enabled = state.duration != null,
            valueRange = 0f..(state.duration ?: 1L).toFloat(),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics {
                contentDescription = "Position"
                stateDescription = "$elapsed of $total"
            },
        )
        Text(total, color = Color.White, fontSize = 13.sp)
    }
}

/** Two bars; the core Material icons have Play but no Pause. */
private val PauseIcon: ImageVector = ImageVector.Builder("Pause", 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString("M6 5h4v14H6zM14 5h4v14h-4z").toNodes(), fill = SolidColor(Color.White))
    .build()
