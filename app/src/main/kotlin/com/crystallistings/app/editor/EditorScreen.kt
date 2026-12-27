package com.crystallistings.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.AspectPreset
import com.crystallistings.domain.CropEdit

/**
 * The crop editor, as in docs/mockups/Editor: [photo] (null while it loads) under a crop box with corner handles,
 * the aspect presets, Rotate, Flip and Reset. Save hands the edit to [onSave]; Keep as is, or Back, [onKeep].
 * [failed] if the photo couldn't be read: then it can only be kept. [saving] while a save is under way.
 *
 * She pinches or double-taps to look closer; that changes only the view, never the edit. [detail] reads the part she
 * is looking at from the photo's file, once the preview is too small for it; null if it can't.
 */
@Composable
fun EditorScreen(
    title: String,
    photo: EditorPhoto?,
    failed: Boolean,
    saving: Boolean,
    onSave: (CropEdit) -> Unit,
    onKeep: () -> Unit,
    detail: suspend (DetailView) -> PhotoDetail? = { null },
) {
    var edit by remember(photo) { mutableStateOf(photo?.edit) }
    // Counts the taps on controls that go back to the whole photo; each new count is shown fitted.
    var fittings by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onKeep)
    val current = edit
    val changeAndRefit = { changed: CropEdit? ->
        edit = changed
        fittings++
    }
    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onKeep) { Text("Keep as is", color = Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
            Text(
                title,
                Modifier.weight(1f),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = { current?.let(onSave) },
                enabled = current != null && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Amethyst, contentColor = Color.White),
            ) {
                Text("Save", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp))
                .background(Stage),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Text("Couldn't open this photo.", color = Muted, fontSize = 15.sp)
            } else if (photo != null && current != null) {
                CropArea(photo, current, fittings, onEdit = { edit = it }, detail = detail)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            AspectPreset.entries.forEach { preset ->
                PresetChip(preset.label, selected = current?.preset == preset, enabled = current != null) {
                    changeAndRefit(current?.withPreset(preset))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 18.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Tool("Rotate", RotateIcon, enabled = current != null) { changeAndRefit(current?.rotated()) }
            Tool("Flip", FlipIcon, enabled = current != null) { changeAndRefit(current?.flipped()) }
            Tool("Reset", ResetIcon, enabled = current != null) { changeAndRefit(current?.reset()) }
        }
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) Color.White else Color.Transparent)
            .border(1.dp, if (selected) Color.White else ChipBorder, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Night else Muted,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun Tool(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(72.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        val colour = if (enabled) Color.White else Muted.copy(alpha = 0.5f)
        Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.size(24.dp))
        Text(label, color = colour, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** A 24×24 line icon from SVG path data, as drawn in docs/mockups/Editor. */
private fun lineIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { path ->
            addPath(
                addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private val RotateIcon = lineIcon("Rotate", "M4 12a8 8 0 1 0 2.3-5.6", "M4 4v4h4")
private val FlipIcon = lineIcon("Flip", "M12 3v18M5 8l-3 4 3 4M19 8l3 4-3 4")
private val ResetIcon = lineIcon("Reset", "M3 12a9 9 0 1 0 3-6.7L3 8", "M3 3v5h5")

// Colours from docs/mockups/Editor.
private val Night = Color(0xFF0F0E13)
private val Stage = Color(0xFF1B1922)
private val Muted = Color(0xFFD9D6E3)
private val ChipBorder = Color(0xFF3A3745)
private val Amethyst = Color(0xFF5B3FB0)
