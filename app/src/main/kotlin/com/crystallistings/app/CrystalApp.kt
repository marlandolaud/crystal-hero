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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val LISTINGS = "listings"
private const val NEW_LISTING = "listing/new"
private const val EDIT_LISTING = "listing/{id}"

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
            ListingFormRoute(viewModel, id = null, initial = ListingForm(""), status = null, onDone = { nav.popBackStack() })
        }
        composable(EDIT_LISTING) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            var listing by remember(id) { mutableStateOf<Listing?>(null) }
            LaunchedEffect(id) {
                listing = viewModel.load(id)
                // Its folder is gone (removed outside the app): nothing to edit, so go back.
                if (listing == null) nav.popBackStack()
            }
            listing?.let {
                ListingFormRoute(viewModel, id, it.toForm(), status = it.status.label, onDone = { nav.popBackStack() })
            }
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
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var errors by remember { mutableStateOf(FormErrors()) }
    var saving by remember { mutableStateOf(false) }
    ListingScreen(
        initial = initial,
        errors = errors,
        status = status,
        onSave = { form ->
            // One save at a time: a double tap must not create the listing twice.
            if (!saving) {
                saving = true
                // Main thread: navigation and Compose state must be touched there once the save is done.
                scope.launch(Dispatchers.Main.immediate) {
                    val refused = viewModel.save(id, form)
                    if (refused == null) {
                        onDone()
                    } else {
                        errors = refused
                        saving = false
                    }
                }
            }
        },
        onBack = onDone,
    )
}

private fun Listing.toForm() = ListingForm(title, description, price?.toPlainString().orEmpty())
