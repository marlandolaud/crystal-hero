package com.crystallistings.app.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.DisposableEffect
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
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableLongStateOf
import com.crystallistings.app.CrystalApplication
import com.crystallistings.app.ListingsViewModel
import com.crystallistings.domain.VideoQuality
import com.crystallistings.domain.chooseVideoQuality
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import com.crystallistings.domain.Listing
import com.crystallistings.domain.mediaCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

private enum class Permission { Asking, Granted, Refused }

/**
 * The camera for listing [id]: asks for camera permission (explaining why if it is refused), then saves
 * each shot into the listing through [viewModel]. [onPhotoTaken] is told of each photo once saved (to open it in
 * the editor); [onDone] goes back to the listing.
 */
@Composable
fun CameraRoute(
    viewModel: ListingsViewModel,
    id: String,
    camera: ListingCamera,
    onDone: () -> Unit,
    videoSettings: VideoSettings = (LocalContext.current.applicationContext as CrystalApplication).videoSettings,
    onPhotoTaken: (File) -> Unit = {},
) {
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
        Permission.Granted -> ShootingRoute(viewModel, id, camera, videoSettings, onDone, onPhotoTaken)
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
private fun ShootingRoute(
    viewModel: ListingsViewModel,
    id: String,
    camera: ListingCamera,
    videoSettings: VideoSettings,
    onDone: () -> Unit,
    onPhotoTaken: (File) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var listing by remember { mutableStateOf<Listing?>(null) }
    var lastShot by remember { mutableStateOf<File?>(null) }
    var flash by rememberSaveable { mutableStateOf(Flash.Off) }
    var lens by rememberSaveable { mutableStateOf(Lens.Back) }
    var mode by rememberSaveable { mutableStateOf(CameraMode.Photo) }
    var shooting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Video: the setting (1080p or 4K), and what this lens can record, asked for once video is wanted.
    var setting by remember { mutableStateOf(videoSettings.quality) }
    var supported by remember(lens) { mutableStateOf<Set<VideoQuality>?>(null) }
    LaunchedEffect(lens, mode) {
        if (mode == CameraMode.Video && supported == null) {
            supported = runCatching { camera.videoQualities(lens) }.getOrDefault(emptySet())
        }
    }
    val quality = supported?.let { chooseVideoQuality(setting, it) }

    // Sound: asked for the first time she switches to video on each visit; refused, video records silently.
    fun micGranted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var micAllowed by remember { mutableStateOf(micGranted()) }
    var askedMic by rememberSaveable { mutableStateOf(false) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micAllowed = it }
    LifecycleResumeEffect(Unit) {
        micAllowed = micGranted()
        onPauseOrDispose {}
    }

    // A recording runs until this is completed; null when not recording.
    var stopper by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var leaveAfterRecording by remember { mutableStateOf(false) }
    // Turning the phone would recreate the screen and end the recording, losing the clip: hold it still meanwhile.
    DisposableEffect(recording) {
        val activity = context.findActivity()
        val before = activity?.requestedOrientation
        val locked = recording && activity != null
        if (locked) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose { if (locked && before != null) activity?.requestedOrientation = before }
    }
    LaunchedEffect(recording) {
        elapsed = 0
        while (recording) {
            delay(SECOND)
            elapsed += SECOND
        }
    }

    LaunchedEffect(id) {
        listing = viewModel.load(id)
        // No longer on the phone (removed meanwhile): nothing to save into, so close.
        if (listing == null) onDone() else lastShot = viewModel.photoFiles(id).lastOrNull()
    }

    /** Stops a recording, saving it, then leaves; or just leaves. */
    fun finish() {
        val stop = stopper
        if (stop == null) {
            onDone()
        } else {
            leaveAfterRecording = true
            shooting = true
            stop.complete(Unit)
        }
    }
    BackHandler(enabled = stopper != null) { finish() }

    /** Shows [taken], the listing with the new shot in it, or [failure] if there is none. */
    suspend fun show(taken: Listing?, failure: String) {
        if (taken == null) {
            error = failure
        } else {
            listing = taken
            lastShot = viewModel.photoFiles(id).lastOrNull()
        }
    }

    fun takePhoto() {
        shooting = true
        error = null
        scope.launch(Dispatchers.Main.immediate) {
            val taken = viewModel.takePhoto(id, camera)
            show(taken, "Couldn't take that photo. Try again.")
            shooting = false
            if (taken != null) lastShot?.let(onPhotoTaken)
        }
    }

    fun startOrStopRecording() {
        stopper?.let { stop ->
            shooting = true
            stop.complete(Unit)
            return
        }
        val stop = CompletableDeferred<Unit>()
        stopper = stop
        shooting = true
        error = null
        scope.launch(Dispatchers.Main.immediate) {
            val onStarted = {
                recording = true
                shooting = false
            }
            val taken = viewModel.recordVideo(id, camera, audio = micGranted(), onStarted = onStarted) { stop.await() }
            recording = false
            stopper = null
            shooting = false
            show(taken, "Couldn't record that video. Try again.")
            if (leaveAfterRecording) onDone()
        }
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
            mode = mode,
            quality = quality,
            noVideo = supported != null && quality == null,
            recording = recording,
            elapsed = elapsed,
            silent = askedMic && !micAllowed,
        ),
        onShutter = { if (mode == CameraMode.Video) startOrStopRecording() else takePhoto() },
        onFlash = { flash = flash.next() },
        onFlip = { lens = if (lens == Lens.Back) Lens.Front else Lens.Back },
        onDone = ::finish,
        preview = { modifier -> camera.Preview(lens, flash, mode, quality, modifier) },
        onMode = { chosen ->
            mode = chosen
            error = null
            if (chosen == CameraMode.Video && !micAllowed && !askedMic) {
                askedMic = true
                askMic.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onQuality = {
            setting = setting.otherSetting()
            videoSettings.quality = setting
        },
    )
}

private const val SECOND = 1_000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
