package com.crystallistings.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.SaveResult
import com.crystallistings.app.camera.CameraRoute
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LISTINGS = "listings"
private const val NEW_LISTING = "listing/new"
private const val EDIT_LISTING = "listing/{id}"
private const val CAMERA = "listing/{id}/camera"

/** The app's screens and how she moves between them. */
@Composable
fun CrystalApp(viewModel: ListingsViewModel) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = LISTINGS) {
        composable(LISTINGS) {
            val view by viewModel.view.collectAsState()
            // Blank (not "No listings yet") for the moment before the index has been read.
            ListingsScreen(
                view = view ?: ListingsView.Showing(emptyList()),
                onNewListing = { nav.navigate(NEW_LISTING) },
                onOpenListing = { id -> nav.navigate("listing/$id") },
            )
        }
        composable(NEW_LISTING) {
            ListingFormRoute(
                viewModel,
                id = null,
                initial = ListingForm(""),
                status = null,
                photos = emptyList(),
                onDone = { nav.popBackStack() },
                onTakePhotos = { id ->
                    // Saved now, so from here on it is that listing, open for editing, with the camera on top.
                    nav.navigate("listing/$id") { popUpTo(NEW_LISTING) { inclusive = true } }
                    nav.navigate("listing/$id/camera")
                },
            )
        }
        composable(EDIT_LISTING) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            var listing by remember(id) { mutableStateOf<Listing?>(null) }
            var photos by remember(id) { mutableStateOf(emptyList<File>()) }
            LaunchedEffect(id) {
                // On the main thread throughout: navigation and Compose state are touched between the loads.
                withContext(Dispatchers.Main.immediate) {
                    listing = viewModel.load(id)
                    // Its folder is gone (removed outside the app): nothing to edit, so go back.
                    if (listing == null) nav.popBackStack() else photos = viewModel.photoFiles(id)
                }
            }
            listing?.let {
                ListingFormRoute(
                    viewModel,
                    id,
                    it.toForm(),
                    status = it.status.label,
                    photos = photos,
                    onDone = { nav.popBackStack() },
                    onTakePhotos = { nav.navigate("listing/$id/camera") },
                )
            }
        }
        composable(CAMERA) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            val context = LocalContext.current
            val camera = remember { (context.applicationContext as CrystalApplication).cameraFactory(context) }
            CameraRoute(viewModel, id, camera, onDone = { nav.popBackStack() })
        }
    }
}

/** The listing form, saving through [viewModel]: closes once saved, or shows why it couldn't be. */
@Composable
private fun ListingFormRoute(
    viewModel: ListingsViewModel,
    id: String?,
    initial: ListingForm,
    status: String?,
    photos: List<File>,
    onDone: () -> Unit,
    onTakePhotos: (id: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var errors by remember { mutableStateOf(FormErrors()) }
    var saving by remember { mutableStateOf(false) }
    /** Saves [form], then [then] with the saved listing's id; or shows why it couldn't be saved. */
    fun save(form: ListingForm, then: (String) -> Unit) {
        // One save at a time: a double tap must not create the listing twice.
        if (saving) return
        saving = true
        // Main thread: navigation and Compose state must be touched there once the save is done.
        scope.launch(Dispatchers.Main.immediate) {
            when (val result = viewModel.save(id, form)) {
                // Still "saving" while this screen leaves, so a tap during the transition can't save again.
                is SaveResult.Saved -> then(result.listing.id)
                is SaveResult.Invalid -> {
                    errors = result.errors
                    saving = false
                }
            }
        }
    }
    ListingScreen(
        initial = initial,
        errors = errors,
        status = status,
        photos = photos,
        onSave = { form -> save(form) { onDone() } },
        onBack = onDone,
        // Take photos saves what she typed first, so the camera has a listing folder to save into.
        onTakePhotos = { form -> save(form, onTakePhotos) },
    )
}

private fun Listing.toForm() = ListingForm(title, description, price?.toPlainString().orEmpty())
