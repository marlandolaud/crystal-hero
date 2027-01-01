package com.crystallistings.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.DocumentsContract
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.gallery.FakeMediaStore
import com.crystallistings.app.gallery.FakePhoneStorage
import com.crystallistings.app.gallery.MediaStoreGallery
import com.crystallistings.app.gallery.allFiles
import com.crystallistings.app.gallery.sharedStorage
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.Executors

private const val NOTE = "If Google Photos backs up all device folders, it will include this one."
private const val NOT_ON_PHONE = "Pick a folder in the phone's own storage, not on an SD card or in the cloud."
private const val NOT_SHOWN = "Galleries don't show what's in that folder. Pick another."
private const val COPY = "Copy images to gallery"
private const val REMOVE = "Remove images from gallery"

/** Integration: the Gallery folder in Settings, and copying into it, through the real app on a simulated phone. */
@RunWith(AndroidJUnit4::class)
class GalleryFolderFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val storage = sharedStorage()
    private lateinit var phone: FakePhoneStorage

    @Before
    fun setUp() {
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.gallery = MediaStoreGallery(app, { app.settings.galleryFolder }, { })
        phone = FakePhoneStorage.install()
        FakeMediaStore.install()
        File(storage, "Pictures/For sale").mkdirs()
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    private fun shown(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            shown(matcher)
        }
        return compose.onNode(matcher)
    }

    private fun waitFor(text: String) = waitFor(hasText(text))

    /** The Gallery folder row, showing [folder]. */
    private fun row(folder: String) = waitFor(hasText("Gallery folder") and hasText(folder))

    private fun inSettings(then: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasContentDescription("Settings")).performClick()
            waitFor("Test connection")
            then(it)
        }

    /** The folder picker the app opened, by the row that shows [folder]. */
    private fun ActivityScenario<MainActivity>.openPicker(folder: String): Intent {
        row(folder).performScrollTo().performClick()
        var opened: Intent? = null
        compose.waitUntil(5_000) {
            onActivity { activity: Activity -> opened = opened ?: shadowOf(activity).nextStartedActivity }
            opened != null
        }
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, opened!!.action)
        return opened!!
    }

    /** Taps the row showing [from] and picks [tree] in Android's folder picker, or cancels it if null. */
    private fun ActivityScenario<MainActivity>.pick(tree: Uri?, from: String) {
        val picker = openPicker(from)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        onActivity {
            if (tree == null) shadowOf(it).receiveResult(picker, Activity.RESULT_CANCELED, null)
            else shadowOf(it).receiveResult(picker, Activity.RESULT_OK, Intent().setData(tree).addFlags(flags))
        }
    }

    private fun forSale() = FakePhoneStorage.tree("Pictures/For sale")

    private fun kept() = app.contentResolver.persistedUriPermissions.filter { it.isReadPermission && it.isWritePermission }.map { it.uri }

    @Test
    fun untilShePicksItIsPicturesAndTheGooglePhotosLineIsThere() {
        inSettings {
            row("Pictures").performScrollTo().assertIsDisplayed()
            waitFor(NOTE).performScrollTo().assertIsDisplayed()
            assertFalse(shown(hasText("Use Pictures")))
        }
    }

    @Test
    fun theFolderShePicksIsShownAndKeptWithAccessToItAfterARestart() {
        inSettings { it.pick(forSale(), from = "Pictures"); row("Pictures/For sale") }

        assertEquals(forSale().toString(), app.settings.galleryFolder)
        assertEquals(listOf(forSale()), kept())
        inSettings {
            row("Pictures/For sale")
            waitFor(NOTE)
            waitFor("Use Pictures")
        }
    }

    @Test
    fun thePickerOpensAtTheFolderInUse() {
        fun Intent.start() = DocumentsContract.getDocumentId(@Suppress("DEPRECATION") getParcelableExtra<Uri>(DocumentsContract.EXTRA_INITIAL_URI)!!)
        inSettings {
            assertEquals("primary:Pictures", it.openPicker("Pictures").start())
        }
        app.settings.galleryFolder = forSale().toString()
        inSettings {
            assertEquals("primary:Pictures/For sale", it.openPicker("Pictures/For sale").start())
        }
    }

    @Test
    fun cancellingThePickerChangesNothing() {
        inSettings {
            it.pick(forSale(), from = "Pictures")
            it.pick(null, from = "Pictures/For sale")

            row("Pictures/For sale")
            assertEquals(forSale().toString(), app.settings.galleryFolder)
        }
    }

    @Test
    fun usePicturesGoesBackToTheDefaultAndThenIsGone() {
        inSettings {
            it.pick(forSale(), from = "Pictures")
            waitFor("Use Pictures").performScrollTo().performClick()

            row("Pictures")
            assertFalse(shown(hasText("Use Pictures")))
            assertNull(app.settings.galleryFolder)
            // Listings may have copies there still.
            assertEquals(listOf(forSale()), kept())
        }
    }

    @Test
    fun dcimIsAcceptedWithNoWarning() {
        inSettings {
            it.pick(FakePhoneStorage.tree("DCIM"), from = "Pictures")

            row("DCIM")
            assertFalse(shown(hasText(NOT_SHOWN)))
            assertFalse(shown(hasText(NOT_ON_PHONE)))
        }
    }

    @Test
    fun aFolderOnAnSdCardOrInTheCloudIsRefusedAndThePreviousOneStays() {
        val sdCard = DocumentsContract.buildTreeDocumentUri(FakePhoneStorage.AUTHORITY, "1A2B-3C4D:Pictures")
        // Its id looks like the phone's own.
        val cloud = DocumentsContract.buildTreeDocumentUri("com.example.cloud", "primary:Pictures")
        for (elsewhere in listOf(sdCard, cloud)) {
            app.settings.galleryFolder = forSale().toString()
            inSettings {
                it.pick(elsewhere, from = "Pictures/For sale")

                waitFor(NOT_ON_PHONE).performScrollTo().assertIsDisplayed()
                row("Pictures/For sale")
                assertEquals(forSale().toString(), app.settings.galleryFolder)
                assertEquals(emptyList<Uri>(), kept())
            }
        }
    }

    @Test
    fun aFolderGalleriesPassOverIsRefusedUntilSheGivesAGoodOne() {
        File(storage, "Pictures/Private/Stones").mkdirs()
        File(storage, "Pictures/Private/.nomedia").createNewFile()
        inSettings {
            it.pick(FakePhoneStorage.tree("Pictures/Private/Stones"), from = "Pictures")
            waitFor(NOT_SHOWN)
            row("Pictures")
            assertNull(app.settings.galleryFolder)

            it.pick(FakePhoneStorage.tree("Pictures/.stones"), from = "Pictures")
            waitFor(NOT_SHOWN)
            row("Pictures")

            it.pick(forSale(), from = "Pictures")
            row("Pictures/For sale")
            assertFalse(shown(hasText(NOT_SHOWN)))
        }
    }

    @Test
    fun usePicturesClearsARefusal() {
        app.settings.galleryFolder = forSale().toString()
        inSettings {
            it.pick(FakePhoneStorage.tree(".stones"), from = "Pictures/For sale")
            waitFor(NOT_SHOWN)
            waitFor("Use Pictures").performScrollTo().performClick()

            row("Pictures")
            assertFalse(shown(hasText(NOT_SHOWN)))
        }
    }

    private fun makeQuartz(): String = onWorkerThread {
        val id = (app.listings.create(ListingForm("Quartz point", "Clear quartz", "24")) as SaveResult.Saved).listing.id
        app.listings.addPhoto(id, app.listings.newCapture(id).apply { writeBytes(byteArrayOf(1)) })
        id
    }

    private fun tap(text: String) = waitFor(hasText(text) and isEnabled()).performScrollTo().performClick()

    private fun inQuartz(then: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz point").performClick()
            waitFor("Save")
            then(it)
        }

    @Test
    fun aListingIsCopiedIntoThePickedFolderAndRemoved() {
        makeQuartz()
        app.settings.galleryFolder = forSale().toString()
        inQuartz {
            tap(COPY)
            waitFor(REMOVE)
            assertEquals("Pictures/For sale", storage.allFiles().single().substringBefore("/20"))

            tap(REMOVE)
            waitFor(COPY)
            assertEquals(emptyList<String>(), storage.allFiles())
        }
    }

    @Test
    fun whenThePickedFolderIsGoneSheIsToldToPickAnotherAndNothingIsCopied() {
        makeQuartz()
        app.settings.galleryFolder = forSale().toString()
        File(storage, "Pictures/For sale").delete()
        inQuartz {
            tap(COPY)

            waitFor("Your gallery folder can't be used any more. Pick another in Settings.").assertIsDisplayed()
            waitFor(COPY)
            assertEquals(emptyList<String>(), storage.allFiles())
        }
    }

    @Test
    fun aListingWhoseFolderWasDeletedWithItsCopiesCanStillBeDeleted() {
        val id = makeQuartz()
        app.settings.galleryFolder = forSale().toString()
        onWorkerThread { app.gallery.copy(id, "Quartz", app.listings.photoFiles(id)) }
        listOf("Quartz/01.jpg", "Quartz", "").forEach { File(storage, "Pictures/For sale/$it").delete() }
        inQuartz {
            waitFor(COPY)
            tap("Delete listing")
            waitFor("No").performClick()
            waitFor("Delete it").performClick()

            waitFor("New listing")
            assertNull(onWorkerThread { app.listings.get(id) })
        }
    }

    @Test
    @Config(sdk = [28])
    fun onAndroid9APickedFolderNeedsNoStorageAccessButPicturesStillDoes() {
        makeQuartz()
        app.settings.galleryFolder = forSale().toString()
        inQuartz { scenario ->
            fun asked(): Intent? {
                var asked: Intent? = null
                scenario.onActivity { activity: Activity -> asked = shadowOf(activity).nextStartedActivity }
                return asked
            }
            tap(COPY)
            waitFor(REMOVE)
            assertNull(asked())

            tap(REMOVE)
            waitFor(COPY)
            app.settings.galleryFolder = null
            tap(COPY)
            compose.waitForIdle()
            val request = asked()
            assertNotNull(request)
            val names = request!!.getStringArrayExtra("android.content.pm.extra.REQUEST_PERMISSIONS_NAMES")!!
            assertTrue(Manifest.permission.WRITE_EXTERNAL_STORAGE in names)
        }
    }
}
