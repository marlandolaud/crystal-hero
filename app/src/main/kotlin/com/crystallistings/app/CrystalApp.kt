package com.crystallistings.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.crystallistings.app.camera.CameraRoute
import com.crystallistings.app.editor.EditorRoute
import com.crystallistings.app.editor.writeThumbnail
import com.crystallistings.app.gallery.GalleryFolder
import com.crystallistings.app.money.AddPurchaseScreen
import com.crystallistings.app.money.MoneyScreen
import com.crystallistings.app.money.MoneyViewModel
import com.crystallistings.app.money.PurchaseEditing
import com.crystallistings.app.money.receiptFrom
import com.crystallistings.app.player.PlayerRoute
import com.crystallistings.app.settings.SettingsScreen
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.app.settings.SettingsViewModel
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.PurchaseChoice
import com.crystallistings.domain.PurchaseErrors
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.piecesUsed
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.Platform
import com.crystallistings.domain.UsedPurchase
import com.crystallistings.domain.pieceCostNotice
import com.crystallistings.domain.SaleErrors
import com.crystallistings.domain.SaleResult
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.SoldSummary
import com.crystallistings.domain.soldSummary
import com.crystallistings.domain.Sending
import com.crystallistings.domain.ShareRebuild
import com.crystallistings.domain.isVideo
import com.crystallistings.domain.moved
import com.crystallistings.domain.saleForm
import com.crystallistings.domain.with
import com.crystallistings.domain.whyNoGallery
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LISTINGS = "listings"
private const val NEW_LISTING = "listing/new"
private const val EDIT_LISTING = "listing/{id}"
private const val CAMERA = "listing/{id}/camera"
private const val EDITOR = "listing/{id}/photo/{name}"
private const val PLAYER = "listing/{id}/video/{name}"
private const val SETTINGS = "settings"
private const val MONEY = "money"
private const val ADD_PURCHASE = "money/add"
private const val EDIT_PURCHASE = "money/purchase/{id}"
private const val NEW_PURCHASE_FOR_LISTING = "listing/purchase/new"
private const val SALE = "listing/{id}/sale"

/** Where New bulk purchase leaves the id of the purchase she logged, for the listing screen it goes back to. */
private const val NEW_PURCHASE = "newPurchase"

private const val STILL_IN_GALLERY = "Couldn't remove the images from the gallery. Try again."

/**
 * Whether the app may add to the gallery now. From Android 10 on it always may; before, only once she allows it, or in
 * a folder she has picked, which is allowing it there.
 */
private fun mayWriteToGallery(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
    (context.applicationContext as CrystalApplication).settings.galleryFolder != null ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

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
                onOpenSettings = { nav.navigate(SETTINGS) },
                onOpenMoney = { nav.navigate(MONEY) },
                search = viewModel.search,
                onSearch = viewModel::search,
            )
        }
        composable(SETTINGS) {
            val app = LocalContext.current.applicationContext as CrystalApplication
            val settings = viewModel {
                SettingsViewModel(
                    app.settings,
                    app.sambaShare,
                    rebuildFromShare = { progress ->
                        app.shareFiles()?.let { ShareRebuild(app.listings, app.purchases).rebuild(it, ::writeThumbnail, progress) }
                    },
                    onRebuilt = viewModel::reload,
                    folder = GalleryFolder(app, app.settings),
                )
            }
            SettingsRoute(settings, onBack = { nav.popBackStack() })
        }
        composable(MONEY) { entry ->
            val money = moneyViewModel(entry)
            val purchases by money.summaries.collectAsState()
            val year by money.year.collectAsState()
            val report by money.report.collectAsState()
            val search by money.search.collectAsState()
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            MoneyScreen(
                purchases = purchases,
                onBack = { nav.popBackStack() },
                onAddPurchase = { nav.navigate(ADD_PURCHASE) },
                year = year,
                onPickYear = money::pickYear,
                onYearEndReport = {
                    year?.year?.let { picked ->
                        scope.launch {
                            money.yearEndReport(picked)?.let { context.startActivity(reportShareChooser(context, it)) }
                        }
                    }
                },
                report = report,
                onOpenPurchase = { id -> nav.navigate("money/purchase/$id") },
                search = search,
                onSearch = money::search,
            )
        }
        composable(EDIT_PURCHASE) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            // The Money screen's, so the list it goes back to already shows the edit.
            val money = moneyViewModel(remember(entry) { nav.getBackStackEntry(MONEY) })
            EditPurchaseRoute(money, id, onDone = { nav.popBackStack() })
        }
        composable(ADD_PURCHASE) {
            // The Money screen's, so the list it goes back to already has the new purchase.
            val money = moneyViewModel(remember(it) { nav.getBackStackEntry(MONEY) })
            AddPurchaseRoute(money, onDone = { nav.popBackStack() })
        }
        composable(NEW_PURCHASE_FOR_LISTING) { entry ->
            // Its own, kept with this screen: nothing on Money needs to hear of it.
            val money = moneyViewModel(entry)
            AddPurchaseRoute(money, back = "Back to listing", onDone = { saved ->
                // Back to the listing, which adds it.
                saved?.let { nav.previousBackStackEntry?.savedStateHandle?.set(NEW_PURCHASE, it) }
                nav.popBackStack()
            })
        }
        composable(NEW_LISTING) { entry ->
            ListingFormRoute(
                viewModel,
                entry.savedStateHandle,
                onNewPurchase = { nav.navigate(NEW_PURCHASE_FOR_LISTING) },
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
            // Whether its full-size files are on the phone; once removed, only thumbnails are shown.
            var onPhone by remember(id) { mutableStateOf(true) }
            // Whether all of them are: if not, only thumbnails are shown, and copying them brings the rest back first.
            var allHere by remember(id) { mutableStateOf(true) }
            val scope = rememberCoroutineScope()
            val snackbar = remember { SnackbarHostState() }
            var changes by remember(id) { mutableIntStateOf(0) }
            // Where it is posted, as saved, and as the buttons show it: a tap shows at once, before it is saved.
            var savedPostedOn by remember(id) { mutableStateOf(emptyList<Platform>()) }
            var postedOn by remember(id) { mutableStateOf(emptyList<Platform>()) }
            var postings by remember(id) { mutableIntStateOf(0) }
            // Whether its copies are in the phone's gallery, and how far a copy there has got.
            var inGallery by remember(id) { mutableStateOf(false) }
            val toGallery by viewModel.toGallery.collectAsState()
            /** Looks again at which of its files are on the phone and in the gallery. */
            suspend fun lookAtFiles() {
                onPhone = viewModel.onPhone(id)
                allHere = viewModel.allOnPhone(id)
                photos = viewModel.previewFiles(id)
                inGallery = viewModel.inGallery(id)
            }
            // A copy that ended, perhaps while she was away from this screen: shown, and said once.
            LaunchedEffect(toGallery[id]) {
                withContext(Dispatchers.Main.immediate) {
                    val ended = toGallery[id] as? ToGallery.Finished ?: return@withContext
                    lookAtFiles()
                    viewModel.toldOfCopy(id)
                    val said = when {
                        ended.copied -> "Copied to the gallery"
                        else -> ended.why ?: "Couldn't copy the images to the gallery. Try again."
                    }
                    scope.launch { snackbar.showSnackbar(said) }
                }
            }
            val askForStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
                if (allowed) {
                    viewModel.copyToGallery(id)
                } else {
                    scope.launch { snackbar.showSnackbar("Allow storage access to copy images to the gallery") }
                }
            }
            // Looked at each time she comes to this screen: she may have deleted them in her gallery app meanwhile.
            LifecycleResumeEffect(id) {
                val look = scope.launch(Dispatchers.Main.immediate) { inGallery = viewModel.inGallery(id) }
                onPauseOrDispose { look.cancel() }
            }
            /**
             * Shows [shown] straight away (if any), then the files [change] leaves; if it couldn't be done, the
             * files as they are on the phone, and why.
             */
            fun changePhotos(shown: List<File>?, failed: String, change: suspend () -> List<File>?) {
                shown?.let { photos = it }
                val mine = ++changes
                // Main thread: Compose state is touched once the change is done.
                scope.launch(Dispatchers.Main.immediate) {
                    val files = change() ?: viewModel.photoFiles(id).also { scope.launch { snackbar.showSnackbar(failed) } }
                    // Only the latest change's files are shown: an earlier one finishing late would undo a later
                    // move on screen for a moment.
                    if (mine == changes) photos = files
                }
            }
            /** Turns [platform] [on] or off at once, then saves it; if it can't be, the button goes back, and she is told. */
            fun post(platform: Platform, on: Boolean) {
                postedOn = postedOn.with(platform, on)
                val mine = ++postings
                // Main thread: Compose state is touched once it is saved.
                scope.launch(Dispatchers.Main.immediate) {
                    val saved = viewModel.setPosted(id, platform, on)
                    if (saved != null) {
                        savedPostedOn = saved
                    } else {
                        scope.launch { snackbar.showSnackbar("Couldn't save where it's posted. Try again.") }
                    }
                    // Only once her latest tap is done: until then the buttons already show where it is heading.
                    if (mine == postings) postedOn = savedPostedOn
                }
            }
            LaunchedEffect(id) {
                // On the main thread throughout: navigation and Compose state are touched between the loads.
                withContext(Dispatchers.Main.immediate) {
                    listing = viewModel.load(id)
                    // Its folder is gone (removed outside the app): nothing to edit, so go back.
                    if (listing == null) {
                        nav.popBackStack()
                    } else {
                        savedPostedOn = listing?.postedOn.orEmpty()
                        postedOn = savedPostedOn
                        onPhone = viewModel.onPhone(id)
                        allHere = viewModel.allOnPhone(id)
                        photos = viewModel.previewFiles(id)
                    }
                }
            }
            val sending by viewModel.sending.collectAsState()
            listing?.let {
                // Uploading, waiting for the share, or couldn't be sent.
                val inFlight = sending[id]
                // A send that just finished may have removed the files (Remove from phone after upload): look again.
                LaunchedEffect(inFlight) {
                    withContext(Dispatchers.Main.immediate) {
                        if (inFlight == null && listing != null) {
                            listing = viewModel.load(id) ?: listing
                            onPhone = viewModel.onPhone(id)
                            allHere = viewModel.allOnPhone(id)
                            inGallery = viewModel.inGallery(id)
                            if (!onPhone) photos = viewModel.previewFiles(id)
                        }
                    }
                }
                // Only from the phone, and only once: not while it is being sent or once it is on the share.
                // Again, though, if it couldn't be sent.
                val sendable = it.status == ListingStatus.Draft && (inFlight == null || inFlight is Sending.Failed)
                // Only once every file is verified on the share, and while the full-size files are still here.
                val removable = it.status == ListingStatus.Uploaded && inFlight == null && onPhone
                val context = LocalContext.current
                ListingFormRoute(
                    viewModel,
                    entry.savedStateHandle,
                    onNewPurchase = { nav.navigate(NEW_PURCHASE_FOR_LISTING) },
                    id,
                    it.toForm(),
                    savedPurchases = it.purchases,
                    status = inFlight?.label ?: it.statusLabel,
                    photos = photos,
                    onDone = { nav.popBackStack() },
                    onTakePhotos = { nav.navigate("listing/$id/camera") },
                    onMovePhoto = { file, to ->
                        // Shown in its new place at once, so the grid doesn't jump back while it is saved.
                        changePhotos(photos.moved(file, to), "Couldn't move that ${kindOf(file)}. Try again.") {
                            viewModel.movePhoto(id, file, to)
                        }
                    },
                    onDeletePhoto = { file ->
                        changePhotos(null, "Couldn't delete that ${kindOf(file)}. Try again.") {
                            viewModel.deletePhoto(id, file)
                        }
                    },
                    onOpenPhoto = { file ->
                        if (isVideo(file.name)) nav.playVideo(id, file) else nav.editPhoto(id, file)
                    },
                    onSendToShare = if (!sendable) null else { _ ->
                        val queued = viewModel.sendToShare(id)
                        // Not waited on: the snackbar stays up until it times out, and Save must work meanwhile.
                        if (queued) nav.popBackStack() else scope.launch { snackbar.showSnackbar("Set up the share in Settings first") }
                        queued
                    },
                    // None of its files are here, though it has some: they went once it was on the share.
                    thumbnailsOnly = !allHere && photos.isNotEmpty(),
                    onRemoveFromPhone = if (!removable) null else {
                        {
                            // Main thread: Compose state is touched once the files are gone.
                            scope.launch(Dispatchers.Main.immediate) {
                                if (viewModel.removeFromPhone(id)) {
                                    lookAtFiles()
                                    if (inGallery) snackbar.showSnackbar(STILL_IN_GALLERY)
                                } else {
                                    snackbar.showSnackbar("Couldn't remove it from the phone. Try again.")
                                }
                            }
                        }
                    },
                    onCopyToGallery = {
                        if (mayWriteToGallery(context)) {
                            viewModel.copyToGallery(id)
                        } else {
                            askForStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    },
                    whyNoGallery = whyNoGallery(photos.size),
                    inGallery = inGallery,
                    onRemoveFromGallery = {
                        // Main thread: Compose state is touched once the copies are gone.
                        scope.launch(Dispatchers.Main.immediate) {
                            val removed = viewModel.removeFromGallery(id)
                            inGallery = viewModel.inGallery(id)
                            if (!removed) snackbar.showSnackbar(STILL_IN_GALLERY)
                        }
                    },
                    copying = toGallery[id] is ToGallery.Copying,
                    downloading = (toGallery[id] as? ToGallery.Downloading)?.let { step -> step.done to step.total },
                    downloadFailed = (toGallery[id] as? ToGallery.NotDownloaded)?.why,
                    snackbar = snackbar,
                    // Coming back, this screen reads the listing again, with the sale as it now is.
                    onMarkSold = { nav.navigate("listing/$id/sale") },
                    sold = it.sale?.let { sale -> soldSummary(sale, it.cost, LocalDate.now()) },
                    postedOn = postedOn,
                    onPost = ::post,
                    // Not while it is on its way to the share: the send would be left with nothing to send. Nor once
                    // sold: its sale is a record to keep, so she undoes it first.
                    onDelete = if (it.sale != null || (inFlight != null && inFlight !is Sending.Failed)) null else {
                        {
                            // Main thread: navigation and the snackbar are touched once it is gone.
                            scope.launch(Dispatchers.Main.immediate) {
                                if (viewModel.delete(id)) {
                                    nav.popBackStack()
                                } else {
                                    // Its copies may have gone even so.
                                    inGallery = viewModel.inGallery(id)
                                    snackbar.showSnackbar("Couldn't delete it. Try again.")
                                }
                            }
                        }
                    },
                )
            }
        }
        composable(SALE) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            SaleRoute(viewModel, id, onDone = { nav.popBackStack() })
        }
        composable(CAMERA) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            val context = LocalContext.current
            val camera = remember { (context.applicationContext as CrystalApplication).cameraFactory(context) }
            CameraRoute(
                viewModel,
                id,
                camera,
                onDone = { nav.popBackStack() },
                // Each photo opens in the editor; Save or Keep as is comes back to the camera.
                onPhotoTaken = { file -> nav.editPhoto(id, file) },
                onPlayVideo = { file -> nav.playVideo(id, file) },
            )
        }
        composable(EDITOR) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            val name = checkNotNull(entry.arguments?.getString("name"))
            EditorRoute(viewModel, id, name, onDone = { nav.popBackStack() })
        }
        composable(PLAYER) { entry ->
            val id = checkNotNull(entry.arguments?.getString("id"))
            val name = checkNotNull(entry.arguments?.getString("name"))
            val context = LocalContext.current
            val player = remember { (context.applicationContext as CrystalApplication).playerFactory(context) }
            PlayerRoute(viewModel, id, name, player, onClose = { nav.popBackStack() })
        }
    }
}

/** Opens the editor on listing [id]'s photo [file]. */
private fun NavController.editPhoto(id: String, file: File) = navigate("listing/$id/photo/${file.name}")

/** Opens the player on listing [id]'s video [file]; once, however fast she taps. */
private fun NavController.playVideo(id: String, file: File) =
    navigate("listing/$id/video/${file.name}") { launchSingleTop = true }

/** The listing form, saving through [viewModel]: closes once saved, or shows why it couldn't be. */
@Composable
private fun ListingFormRoute(
    viewModel: ListingsViewModel,
    /** This screen's place in the back stack's saved state, where New bulk purchase leaves the purchase it logged. */
    handle: SavedStateHandle,
    /** Opens Add purchase, to log a purchase this listing uses without leaving it. */
    onNewPurchase: () -> Unit,
    id: String?,
    initial: ListingForm,
    status: String?,
    photos: List<File>,
    /** The purchases it uses as saved; none for a new listing. */
    savedPurchases: List<UsedPurchase> = emptyList(),
    onDone: () -> Unit,
    onTakePhotos: (id: String) -> Unit,
    onMovePhoto: (File, Int) -> Unit = { _, _ -> },
    onDeletePhoto: (File) -> Unit = {},
    onOpenPhoto: (File) -> Unit = {},
    /** Sends the saved listing; returns whether it was queued (then this screen closes). */
    onSendToShare: (suspend (id: String) -> Boolean)? = null,
    /** Its full-size files have left the phone: [photos] are thumbnails, with nothing to edit or add. */
    thumbnailsOnly: Boolean = false,
    /** Removes its full-size files from the phone, once she confirms; none when it can't be done now. */
    onRemoveFromPhone: (() -> Unit)? = null,
    /** Copies its photos and videos to the phone's gallery. */
    onCopyToGallery: () -> Unit = {},
    /** Why they can't be; a new listing has nothing to copy yet. */
    whyNoGallery: String? = whyNoGallery(files = 0),
    /** Its copies are in the gallery, for [onRemoveFromGallery] to delete. */
    inGallery: Boolean = false,
    onRemoveFromGallery: () -> Unit = {},
    /** Its copies are on their way into the gallery. */
    copying: Boolean = false,
    /** How many of its files are back from the share, of how many, while they come back to be copied. */
    downloading: Pair<Int, Int>? = null,
    /** Why its files couldn't be brought back from the share. */
    downloadFailed: String? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    /** Opens Mark as sold for the saved listing (by id); none for a new listing. */
    onMarkSold: ((id: String) -> Unit)? = null,
    sold: SoldSummary? = null,
    /** Deletes the listing, once she has said it didn't sell and isn't to be kept; none when it can't be now. */
    onDelete: (() -> Unit)? = null,
    /** Where the saved listing is posted. */
    postedOn: List<Platform> = emptyList(),
    /** Turns a platform on or off there; none for a new listing. */
    onPost: ((platform: Platform, on: Boolean) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var errors by remember { mutableStateOf(FormErrors()) }
    var saving by remember { mutableStateOf(false) }
    val logged by handle.getStateFlow<String?>(NEW_PURCHASE, null).collectAsState()
    var purchases by remember { mutableStateOf<List<PurchaseChoice>?>(null) }
    var newPurchase by remember { mutableStateOf<String?>(null) }
    // Read on opening, and again with the purchase she just logged in it, which is then added (once: taken out of
    // the saved state, so it doesn't undo a later pick when the screen is rebuilt).
    LaunchedEffect(logged) {
        withContext(Dispatchers.Main.immediate) {
            purchases = viewModel.purchaseChoices(id)
            if (logged != null) {
                newPurchase = logged
                handle[NEW_PURCHASE] = null
            }
        }
    }
    /**
     * Saves [form], then [then] with the saved listing's id, which returns whether this screen is leaving; or
     * shows why it couldn't be saved.
     */
    fun save(form: ListingForm, then: suspend (String) -> Boolean) {
        // One save at a time: a double tap must not create the listing twice.
        if (saving) return
        saving = true
        // Main thread: navigation and Compose state must be touched there once the save is done.
        scope.launch(Dispatchers.Main.immediate) {
            when (val result = viewModel.save(id, form)) {
                // Still "saving" while this screen leaves, so a tap during the transition can't save again.
                is SaveResult.Saved -> saving = then(result.listing.id)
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
        onSave = { form -> save(form) { onDone(); true } },
        onBack = onDone,
        // Take photos saves what she typed first, so the camera has a listing folder to save into.
        onTakePhotos = { form -> save(form) { onTakePhotos(it); true } },
        onMovePhoto = onMovePhoto,
        onDeletePhoto = onDeletePhoto,
        onOpenPhoto = onOpenPhoto,
        onSendToShare = onSendToShare?.let { send -> { form -> save(form, send) } },
        thumbnailsOnly = thumbnailsOnly,
        onRemoveFromPhone = onRemoveFromPhone,
        onCopyToGallery = onCopyToGallery,
        whyNoGallery = whyNoGallery,
        inGallery = inGallery,
        onRemoveFromGallery = onRemoveFromGallery,
        copying = copying,
        downloading = downloading,
        downloadFailed = downloadFailed,
        snackbar = snackbar,
        purchases = purchases,
        savedPurchases = savedPurchases,
        onNewPurchase = onNewPurchase,
        newPurchase = newPurchase,
        // What she typed is saved first, so the sale is asked for with the price and cost she sees.
        onMarkSold = onMarkSold?.let { open -> { form -> save(form) { open(it); true } } },
        sold = sold,
        onDelete = onDelete,
        postedOn = postedOn,
        onPost = onPost,
    )
}

/**
 * Mark as sold (or Edit sale, once it is sold) for listing [id], saving through [viewModel]: closes once saved or
 * undone, or shows why it couldn't be saved. Back closes it, changing nothing.
 */
@Composable
private fun SaleRoute(viewModel: ListingsViewModel, id: String, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var listing by remember(id) { mutableStateOf<Listing?>(null) }
    var errors by remember { mutableStateOf(SaleErrors()) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        withContext(Dispatchers.Main.immediate) {
            listing = viewModel.load(id)
            if (listing == null) onDone()
        }
    }
    /** Runs [change] once at a time, on the main thread, as navigation and Compose state are touched after it. */
    fun once(change: suspend () -> Unit) {
        if (saving) return
        saving = true
        scope.launch(Dispatchers.Main.immediate) { change() }
    }
    listing?.let {
        val sale = it.sale
        SaleScreen(
            initial = it.saleForm(LocalDate.now()),
            cost = it.cost,
            errors = errors,
            problem = problem,
            onSave = { form ->
                once {
                    when (val result = viewModel.markSold(id, form)) {
                        is SaleResult.Saved -> onDone()
                        is SaleResult.Invalid -> {
                            errors = result.errors
                            problem = null
                            saving = false
                        }
                        null -> {
                            problem = "Couldn't save the sale. Try again."
                            saving = false
                        }
                    }
                }
            },
            onBack = onDone,
            onUndo = if (sale == null) null else {
                {
                    once {
                        if (viewModel.undoSale(id)) {
                            onDone()
                        } else {
                            problem = "Couldn't undo the sale. Try again."
                            saving = false
                        }
                    }
                }
            },
        )
    }
}

private fun Listing.toForm() =
    ListingForm(
        title,
        description,
        price?.toPlainString().orEmpty(),
        purchases.map { PickedPurchase(it.id, it.quantity) },
        otherCost?.toPlainString().orEmpty(),
    )

/** The Money screens' view model, kept with the Money screen's place in the back stack ([owner]). */
@Composable
private fun moneyViewModel(owner: ViewModelStoreOwner): MoneyViewModel {
    val app = LocalContext.current.applicationContext as CrystalApplication
    return viewModel(owner) { MoneyViewModel(
            app.purchases,
            receiptFrom = { receiptFrom(app.contentResolver, it) },
            madeFrom = app.listings::madeFrom,
            years = { app.listings.moneyYears(app.purchases.all()) },
            totals = app.listings::moneyTotals,
            makeReport = app.yearEndReports::make,
            sendReport = app.sendReport::send,
            sendPurchase = app.sendPurchase::send,
            listingsFrom = { id -> app.listings.all().filter { listing -> listing.purchases.any { it.id == id } } },
            changePieceCost = app.listings::changePieceCost,
        ) }
}

/** Her saved sales tax rate while a purchase form is open: [set] keeps a new one, and shows it on the form. */
private class SavedSalesTaxRate(private val settings: SettingsStore) {
    var value by mutableStateOf(settings.salesTaxRate)
        private set

    fun set(rate: BigDecimal) {
        settings.salesTaxRate = rate
        value = rate
    }
}

@Composable
private fun rememberSalesTaxRate(): SavedSalesTaxRate {
    val app = LocalContext.current.applicationContext as CrystalApplication
    return remember { SavedSalesTaxRate(app.settings) }
}

/**
 * Add purchase, saving through [viewModel]: closes once saved ([onDone] with the new purchase's id), or shows why it
 * couldn't be. Back closes it with none.
 */
@Composable
private fun AddPurchaseRoute(viewModel: MoneyViewModel, back: String = "Back to money", onDone: (saved: String?) -> Unit) {
    val scope = rememberCoroutineScope()
    var errors by remember { mutableStateOf(PurchaseErrors()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var receipt by rememberSaveable { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    val salesTaxRate = rememberSalesTaxRate()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        // Backing out of the picker keeps the receipt she had.
        if (picked != null) receipt = picked
    }
    AddPurchaseScreen(
        initial = PurchaseForm(date = LocalDate.now().toString()),
        errors = errors,
        receipt = receipt,
        problem = problem,
        onPickReceipt = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onSave = { form ->
            // One save at a time: a double tap must not log the purchase twice.
            if (!saving) {
                saving = true
                // Main thread: navigation and Compose state are touched once it is saved.
                scope.launch(Dispatchers.Main.immediate) {
                    when (val result = viewModel.add(form, receipt)) {
                        is PurchaseResult.Saved -> onDone(result.purchase.id)
                        is PurchaseResult.Invalid -> {
                            errors = result.errors
                            problem = null
                            saving = false
                        }
                        null -> {
                            errors = PurchaseErrors()
                            problem = "Couldn't read that receipt. Pick it again, or save without one."
                            saving = false
                        }
                    }
                }
            }
        },
        onBack = { onDone(null) },
        back = back,
        salesTaxRate = salesTaxRate.value,
        onSaveSalesTaxRate = salesTaxRate::set,
    )
}

/**
 * Edit purchase: purchase [id], filled in as saved, saving through [viewModel]. Closes once saved, or shows why it
 * couldn't be; Back closes it, changing nothing. Closes straight away if the purchase is no longer on the phone.
 */
@Composable
private fun EditPurchaseRoute(viewModel: MoneyViewModel, id: String, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var editing by remember(id) { mutableStateOf<PurchaseEditing?>(null) }
    var errors by remember { mutableStateOf(PurchaseErrors()) }
    var problem by remember { mutableStateOf<String?>(null) }
    // A receipt she picked to replace the saved one, or the saved one taken away.
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var removed by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val salesTaxRate = rememberSalesTaxRate()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        // Backing out of the picker keeps the receipt she had.
        if (uri != null) {
            picked = uri
            removed = false
        }
    }
    LaunchedEffect(id) {
        withContext(Dispatchers.Main.immediate) {
            editing = viewModel.editing(id)
            if (editing == null) onDone()
        }
    }
    val shown = editing ?: return
    AddPurchaseScreen(
        initial = PurchaseForm.of(shown.purchase),
        title = "Edit purchase",
        errors = errors,
        receipt = picked ?: shown.receipt?.takeUnless { removed }?.let(Uri::fromFile),
        problem = problem,
        piecesHint = piecesUsed(shown.linked, shown.pieces),
        notice = { form -> pieceCostNotice(form, shown.purchase, shown.linked, shown.sold) },
        onPickReceipt = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemoveReceipt = {
            picked = null
            removed = true
        },
        onSave = { form ->
            // One save at a time.
            if (!saving) {
                saving = true
                // Main thread: navigation and Compose state are touched once it is saved.
                scope.launch(Dispatchers.Main.immediate) {
                    when (val result = viewModel.update(id, form, picked, removed)) {
                        is PurchaseResult.Saved -> onDone()
                        is PurchaseResult.Invalid -> {
                            errors = result.errors
                            problem = null
                            saving = false
                        }
                        null -> {
                            errors = PurchaseErrors()
                            problem = "Couldn't read that receipt. Pick it again, or keep the one it has."
                            saving = false
                        }
                    }
                }
            }
        },
        onBack = onDone,
        salesTaxRate = salesTaxRate.value,
        onSaveSalesTaxRate = salesTaxRate::set,
    )
}

/** The Settings screen, showing and saving through [viewModel]. */
@Composable
private fun SettingsRoute(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val samba by viewModel.samba.collectAsState()
    val removeAfterUpload by viewModel.removeAfterUpload.collectAsState()
    val homeWifiOnly by viewModel.homeWifiOnly.collectAsState()
    val status by viewModel.status.collectAsState()
    val rebuild by viewModel.rebuild.collectAsState()
    val salesTaxRate by viewModel.salesTaxRate.collectAsState()
    val galleryFolder by viewModel.galleryFolder.collectAsState()
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree(), viewModel::pickGalleryFolder)
    SettingsScreen(
        samba = samba,
        removeAfterUpload = removeAfterUpload,
        homeWifiOnly = homeWifiOnly,
        status = status,
        onSambaChange = viewModel::changeSamba,
        onRemoveAfterUploadChange = viewModel::changeRemoveAfterUpload,
        onHomeWifiOnlyChange = viewModel::changeHomeWifiOnly,
        onTestConnection = viewModel::testConnection,
        onBack = onBack,
        rebuild = rebuild,
        onRebuild = viewModel::rebuildFromShare,
        salesTaxRate = salesTaxRate,
        onSalesTaxRateChange = viewModel::changeSalesTaxRate,
        galleryFolder = galleryFolder,
        onPickGalleryFolder = { pickFolder.launch(galleryFolder?.document) },
        onUsePictures = viewModel::usePictures,
    )
}
