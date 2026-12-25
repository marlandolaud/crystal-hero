package com.crystallistings.app

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.crystallistings.domain.Zoom

/**
 * [picture] (a file or content URI) full screen, fitted to it on black. She pinches to zoom and drags a zoomed picture
 * around ([Zoom] keeps it within its edges). Back, or the ✕ ([closeLabel] for TalkBack), closes it ([onClose]).
 */
@Composable
fun PictureViewer(picture: Uri, description: String, closeLabel: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var view by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableStateOf<Zoom?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { view = it }
            .pointerInput(Unit) {
                // Until the picture has loaded there is nothing to zoom.
                detectTransformGestures { _, pan, by, _ ->
                    zoom = zoom?.changed(by.toDouble(), pan.x.toDouble(), pan.y.toDouble())
                }
            },
    ) {
        AsyncImage(
            model = picture,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            onSuccess = { loaded ->
                val size = loaded.painter.intrinsicSize
                zoom = Zoom.fit(size.width.toDouble(), size.height.toDouble(), view.width.toDouble(), view.height.toDouble())
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shown = zoom
                    if (shown != null) {
                        scaleX = shown.scale.toFloat()
                        scaleY = shown.scale.toFloat()
                        translationX = shown.x.toFloat()
                        translationY = shown.y.toFloat()
                    }
                },
        )
        IconButton(
            onClick = onClose,
            colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White),
            modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp),
        ) {
            Icon(Icons.Filled.Close, contentDescription = closeLabel)
        }
    }
}
