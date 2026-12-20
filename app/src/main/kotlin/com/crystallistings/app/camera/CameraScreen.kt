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
import coil.compose.AsyncImage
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
)

/** The full-screen camera, laid out as in docs/mockups/Camera. [preview] is the live camera picture. */
@Composable
fun CameraScreen(
    state: CameraState,
    onShutter: () -> Unit,
    onFlash: () -> Unit,
    onFlip: () -> Unit,
    onDone: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
) {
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
                IconButton(onClick = onFlip) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Switch camera", tint = Color.White)
                }
            }
            IconButton(onClick = onFlash) {
                Icon(flashIcon(state.flash), contentDescription = state.flash.label, tint = Color.White)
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
        }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(20.dp), contentAlignment = Alignment.Center) {
            state.error?.let { Text(it, color = Warning, fontSize = 13.sp) }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LastShot(state.lastShot)
            Shutter(enabled = !state.shooting, onClick = onShutter)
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
private fun LastShot(file: File?) {
    val shape = RoundedCornerShape(12.dp)
    if (file == null) {
        Spacer(Modifier.size(56.dp))
    } else {
        AsyncImage(
            model = file,
            contentDescription = "Last photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(shape).background(Lilac, shape).border(2.dp, Color.White, shape),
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
