package com.crystallistings.app.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.crystallistings.app.ListingsViewModel
import com.crystallistings.domain.Listing
import com.crystallistings.domain.mediaCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

private enum class Permission { Asking, Granted, Refused }

/**
 * The camera for listing [id]: asks for camera permission (explaining why if it is refused), then saves
 * each shot into the listing through [viewModel]. [onDone] goes back to the listing.
 */
@Composable
fun CameraRoute(viewModel: ListingsViewModel, id: String, camera: ListingCamera, onDone: () -> Unit) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    // Saved, so turning the phone on the explanation doesn't ask all over again.
    var permission by rememberSaveable { mutableStateOf(if (granted()) Permission.Granted else Permission.Asking) }
    // Back from the app's settings (Open settings), where she may have allowed the camera.
    LifecycleResumeEffect(Unit) {
        if (granted()) permission = Permission.Granted
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission = if (granted) Permission.Granted else Permission.Refused
    }
    LaunchedEffect(Unit) {
        if (permission == Permission.Asking) ask.launch(Manifest.permission.CAMERA)
    }
    when (permission) {
        Permission.Asking -> Box(Modifier.fillMaxSize().background(Color.Black))
        Permission.Granted -> ShootingRoute(viewModel, id, camera, onDone)
        Permission.Refused -> CameraPermissionScreen(
            onAllow = { ask.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            onClose = onDone,
        )
    }
}

@Composable
private fun ShootingRoute(viewModel: ListingsViewModel, id: String, camera: ListingCamera, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var listing by remember { mutableStateOf<Listing?>(null) }
    var lastShot by remember { mutableStateOf<File?>(null) }
    var flash by rememberSaveable { mutableStateOf(Flash.Off) }
    var lens by rememberSaveable { mutableStateOf(Lens.Back) }
    var shooting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        listing = viewModel.load(id)
        // No longer on the phone (removed meanwhile): nothing to save into, so close.
        if (listing == null) onDone() else lastShot = viewModel.photoFiles(id).lastOrNull()
    }
    val shown = listing ?: return
    CameraScreen(
        state = CameraState(
            title = shown.title,
            count = mediaCount(shown.photos),
            lastShot = lastShot,
            flash = flash,
            lens = lens,
            canFlip = camera.canFlip,
            shooting = shooting,
            error = error,
        ),
        onShutter = {
            shooting = true
            error = null
            scope.launch(Dispatchers.Main.immediate) {
                val taken = viewModel.takePhoto(id, camera)
                if (taken == null) {
                    error = "Couldn't take that photo. Try again."
                } else {
                    listing = taken
                    lastShot = viewModel.photoFiles(id).lastOrNull()
                }
                shooting = false
            }
        },
        onFlash = { flash = flash.next() },
        onFlip = { lens = if (lens == Lens.Back) Lens.Front else Lens.Back },
        onDone = onDone,
        preview = { modifier -> camera.Preview(lens, flash, modifier) },
    )
}

/** Shown when camera permission was refused: why the app needs it, and how to allow it. */
@Composable
fun CameraPermissionScreen(onAllow: () -> Unit, onOpenSettings: () -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Allow the camera to take photos", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(
                "Photos go straight into this listing, and stay in the app: they never appear in your gallery " +
                    "or Google Photos. The app only uses the camera while this screen is open.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onAllow, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Allow camera") }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("Open settings") }
            TextButton(onClick = onClose) { Text("Not now") }
        }
    }
}
