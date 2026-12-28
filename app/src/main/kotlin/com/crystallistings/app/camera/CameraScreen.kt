package com.crystallistings.app.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import coil.compose.AsyncImage
import com.crystallistings.domain.VideoQuality
import com.crystallistings.domain.formatDuration
import com.crystallistings.domain.isVideo
import java.io.File

/** What the camera screen shows: the listing it saves into and how the next shot will be taken. */
data class CameraState(
    val title: String,
    /** "5 photos, 1 video": what the listing holds so far. */
    val count: String,
    val lastShot: File? = null,
    val flash: Flash = Flash.Off,
    val lens: Lens = Lens.Back,
    /** The phone has a camera on each side, so Switch camera is offered. */
    val canFlip: Boolean = true,
    /** A shot is being saved; the shutter waits for it. */
    val shooting: Boolean = false,
    val error: String? = null,
    val mode: CameraMode = CameraMode.Photo,
    /** The quality video will be recorded at; null until known, or if the camera can record none. */
    val quality: VideoQuality? = null,
    /** The camera can't record video at any quality the app accepts. */
    val noVideo: Boolean = false,
    val recording: Boolean = false,
    /** How long the current recording has run. */
    val elapsed: Long = 0,
)

/**
 * The full-screen camera, laid out as in docs/mockups/Camera. [preview] is the live camera picture. Tapping the last
 * shot plays it if it is a video ([onPlayLast]), except while recording or saving.
 */
@Composable
fun CameraScreen(
    state: CameraState,
    onShutter: () -> Unit,
    onFlash: () -> Unit,
    onFlip: () -> Unit,
    onDone: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
    onMode: (CameraMode) -> Unit = {},
    onQuality: () -> Unit = {},
    onPlayLast: () -> Unit = {},
) {
    val video = state.mode == CameraMode.Video
    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) {
                Icon(Icons.Filled.Close, contentDescription = "Close camera", tint = Color.White)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("Saving to this listing · ${state.count}", color = Muted, fontSize = 12.sp)
            }
            if (state.canFlip) {
                IconButton(onClick = onFlip, enabled = !state.recording) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Switch camera", tint = if (state.recording) Muted else Color.White)
                }
            }
            // The flash fires for photos; it has nothing to do while recording video.
            if (!video) {
                IconButton(onClick = onFlash) {
                    Icon(flashIcon(state.flash), contentDescription = state.flash.label, tint = Color.White)
                }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Slate),
        ) {
            preview(Modifier.fillMaxSize())
            if (video) VideoBadge(state, onQuality, Modifier.align(Alignment.TopEnd).padding(14.dp))
        }
        ModeToggle(state.mode, enabled = !state.recording && !state.shooting, onMode)
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(20.dp), contentAlignment = Alignment.Center) {
            state.error?.let { Text(it, color = Warning, fontSize = 13.sp) }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LastShot(state.lastShot, enabled = !state.recording && !state.shooting, onPlayLast)
            if (video) {
                RecordButton(state, onShutter)
            } else {
                Shutter(enabled = !state.shooting, onClick = onShutter)
            }
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = Amethyst, contentColor = Color.White),
            ) {
                Text("Done", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LastShot(file: File?, enabled: Boolean, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    if (file == null) {
        Spacer(Modifier.size(56.dp))
    } else {
        val video = isVideo(file.name)
        val tap = if (video) Modifier.clickable(enabled = enabled, onClickLabel = "Play", onClick = onPlay) else Modifier
        AsyncImage(
            model = file,
            contentDescription = if (video) "Last video" else "Last photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(shape).background(Lilac, shape).border(2.dp, Color.White, shape).then(tap),
        )
    }
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(80.dp)
            .border(4.dp, Color.White, CircleShape)
            .semantics {
                contentDescription = "Take photo"
                role = Role.Button
            },
    ) {
        Box(Modifier.size(62.dp).background(if (enabled) Color.White else Muted, CircleShape))
    }
}

/** In video mode, over the preview: the quality it will record at (tap to change), or the time recorded. */
@Composable
private fun VideoBadge(state: CameraState, onQuality: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(15.dp)
    val text = when {
        state.recording -> formatDuration(state.elapsed)
        state.quality != null -> state.quality.label
        state.noVideo -> "This camera can't record video"
        else -> return
    }
    val tappable = !state.recording && state.quality != null
    Row(
        modifier
            .clip(shape)
            .background(Night.copy(alpha = 0.7f), shape)
            .then(if (tappable) Modifier.clickable(onClickLabel = "Change video quality", onClick = onQuality) else Modifier)
            .height(30.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!state.noVideo || state.recording) Box(Modifier.size(8.dp).background(Record, CircleShape))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/** Photo / Video, as in docs/mockups/Camera. */
@Composable
private fun ModeToggle(mode: CameraMode, enabled: Boolean, onMode: (CameraMode) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
        CameraMode.entries.forEach { option ->
            val selected = option == mode
            Box(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) Slate else Color.Transparent)
                    .selectable(selected = selected, enabled = enabled, role = Role.Tab) { if (!selected) onMode(option) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.name,
                    color = if (selected) Warning else Muted,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                )
            }
        }
    }
}

/** The shutter in video mode: a red dot to start recording, a red square to stop. */
@Composable
private fun RecordButton(state: CameraState, onClick: () -> Unit) {
    val enabled = !state.shooting && (state.recording || state.quality != null)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(80.dp)
            .border(4.dp, Color.White, CircleShape)
            .semantics {
                contentDescription = if (state.recording) "Stop recording" else "Start recording"
                role = Role.Button
            },
    ) {
        val color = if (enabled) Record else Muted
        if (state.recording) {
            Box(Modifier.size(30.dp).background(color, RoundedCornerShape(6.dp)))
        } else {
            Box(Modifier.size(60.dp).background(color, CircleShape))
        }
    }
}

private val Record = Color(0xFFF0524F)
private val Night = Color(0xFF0F0E13)
private val Slate = Color(0xFF2A2733)
private val Muted = Color(0xFFB8B4C6)
private val Lilac = Color(0xFFECE8F6)
private val Amethyst = Color(0xFF5B3FB0)
private val Warning = Color(0xFFFFD25E)

// The flash icons from docs/mockups/Camera: a bolt, struck through when off, with an "A" for auto.
private const val BOLT = "M13 3L5 14h6l-1 7 8-11h-6z"
private const val STRIKE = "M4 4l16 16"
private const val LETTER_A = "M17 21l2.5-6 2.5 6M18 19h3"

private fun flashIcon(flash: Flash): ImageVector {
    val paths = when (flash) {
        Flash.Off -> listOf(BOLT, STRIKE)
        Flash.On -> listOf(BOLT)
        Flash.Auto -> listOf(BOLT, LETTER_A)
    }
    return ImageVector.Builder(flash.label, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { path ->
            addPath(
                PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
