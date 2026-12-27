package com.crystallistings.app

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import java.time.LocalDate
import java.util.concurrent.Executors

private const val COPY = "Copy images to gallery"
private const val REMOVE = "Remove images from gallery"

// Android's extras for a permission request and its answer (hidden constants on PackageManager).
private const val PERMISSION_NAMES = "android.content.pm.extra.REQUEST_PERMISSIONS_NAMES"
private const val PERMISSION_RESULTS = "android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS"

/** Integration: Copy images to gallery and the copy icons through the real app, folders and index, the gallery in memory. */
@RunWith(AndroidJUnit4::class)
class GalleryFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val gallery = FakeGallery()
    private lateinit var id: String

    @Before
    fun setUp() {
        app.gallery = gallery
        // Off the main thread: Room won't be used on it.
        id = onWorkerThread {
            (app.listings.create(ListingForm("Quartz point", "Clear quartz from Arkansas", "24")) as SaveResult.Saved)
                .listing.id
        }
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    /** Adds a photo, its bytes standing in for the picture, as the listing's next file. */
    private fun addPhoto(vararg bytes: Byte) = onWorkerThread {
        val capture = app.listings.newCapture(id).apply { writeBytes(bytes) }
        app.listings.addPhoto(id, capture)
    }

    private fun shown(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            shown(matcher)
        }
        return compose.onNode(matcher)
    }

    private fun waitFor(text: String) = waitFor(hasText(text))

    /** Waits for the button [text] to be on, then taps it. */
    private fun tap(text: String) = waitFor(hasText(text) and isEnabled()).performScrollTo().performClick()

    /** Opens Quartz point in the real app, runs [then] on its screen, and closes the app. */
    private fun inQuartz(then: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz point").performClick()
            waitFor("Save")
            then(it)
        }

    @Test
    fun copyingPutsEveryFileInTheListingsFolderInHerOrderAndSaysSo() {
        addPhoto(1, 1)
        addPhoto(2, 2)
        onWorkerThread { app.listings.movePhoto(id, "02.jpg", 0) }
        inQuartz {
            tap(COPY)

            waitFor("Copied to the gallery").assertIsDisplayed()
            waitFor(REMOVE)
            assertFalse(shown(hasText(COPY)))
            assertEquals("${LocalDate.now()} Clear quartz from Arkansas" to listOf(listOf<Byte>(2, 2), listOf<Byte>(1, 1)), gallery.albums[id])
        }
    }

    @Test
    fun removingTakesTheCopiesOutAndLeavesTheAppsOwnFiles() {
        addPhoto(1)
        inQuartz {
            tap(COPY)
            tap(REMOVE)

            waitFor(COPY)
            assertTrue(gallery.albums.isEmpty())
            assertTrue(onWorkerThread { app.listings.photoFiles(id) }.single().isFile)
        }
    }

    @Test
    fun theButtonIsRightAfterTheAppRestarts() {
        addPhoto(1)
        inQuartz {
            tap(COPY)
            waitFor(REMOVE)
        }

        inQuartz { waitFor(REMOVE) }
    }

    @Test
    fun comingBackFromHerGalleryAppWhereSheDeletedThemItOffersToCopyAgain() {
        addPhoto(1)
        inQuartz { scenario ->
            tap(COPY)
            waitFor(REMOVE)

            scenario.moveToState(Lifecycle.State.STARTED)
            gallery.albums.clear()
            scenario.moveToState(Lifecycle.State.RESUMED)

            waitFor(COPY)
        }
    }

    @Test
    fun aCopyThatFailsSaysSoAndCanBeTriedAgain() {
        addPhoto(1)
        gallery.full = true
        inQuartz {
            tap(COPY)

            waitFor("Couldn't copy the images to the gallery. Try again.").assertIsDisplayed()
            gallery.full = false
            tap(COPY)
            waitFor(REMOVE)
        }
    }

    @Test
    fun whileTheCopyRunsTheButtonIsOff() {
        addPhoto(1)
        gallery.hold()
        inQuartz {
            tap(COPY)

            waitFor("Copying to the gallery…")
            waitFor(COPY).assertIsNotEnabled()
            gallery.release()
            waitFor(REMOVE)
        }
    }

    @Test
    fun leavingTheListingWhileTheCopyRunsItIsStillOffOnReturnAndThenSaysItIsDone() {
        addPhoto(1)
        gallery.hold()
        inQuartz {
            tap(COPY)
            waitFor("Copying to the gallery…")
            waitFor(hasContentDescription("Back")).performClick()
            waitFor("New listing")
            waitFor("Quartz point").performClick()

            waitFor("Copying to the gallery…")
            waitFor(COPY).assertIsNotEnabled()
            gallery.release()

            waitFor("Copied to the gallery").assertIsDisplayed()
            waitFor(REMOVE)
        }
    }

    @Test
    fun turningThePhoneWhileTheCopyRunsLosesNothing() {
        addPhoto(1)
        gallery.hold()
        inQuartz { scenario ->
            tap(COPY)
            waitFor("Copying to the gallery…")
            scenario.recreate()

            waitFor("Copying to the gallery…")
            gallery.release()

            waitFor("Copied to the gallery").assertIsDisplayed()
            waitFor(REMOVE)
        }
    }

    @Test
    fun aRemovalThatFailsSaysSoAndTheButtonStays() {
        addPhoto(1)
        inQuartz {
            tap(COPY)
            waitFor(REMOVE)
            gallery.stuck = true
            tap(REMOVE)

            waitFor("Couldn't remove the images from the gallery. Try again.").assertIsDisplayed()
            assertTrue(shown(hasText(REMOVE)))
        }
    }

    @Test
    fun aListingWithNoPhotosCantBeCopiedAndSaysWhy() {
        inQuartz {
            waitFor(COPY).performScrollTo().assertIsNotEnabled()
            waitFor("Take photos to copy them to the gallery").assertIsDisplayed()
        }
    }

    @Test
    fun aNewListingCantBeCopiedYet() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("New listing").performClick()

            waitFor(COPY).performScrollTo().assertIsNotEnabled()
            waitFor("Take photos to copy them to the gallery").assertIsDisplayed()
        }
    }

    private fun deleteListing() {
        tap("Delete listing")
        waitFor("No").performClick()
        waitFor("Delete it").performClick()
    }

    @Test
    fun deletingTheListingDeletesItsGalleryCopiesToo() {
        addPhoto(1)
        gallery.albums[id] = "Quartz" to listOf(listOf(1))
        inQuartz {
            waitFor(REMOVE)
            deleteListing()

            waitFor("New listing")
            assertTrue(gallery.albums.isEmpty())
            assertNull(onWorkerThread { app.listings.get(id) })
        }
    }

    @Test
    fun ifItsGalleryCopiesCantBeDeletedTheListingStaysAndSheIsTold() {
        addPhoto(1)
        gallery.albums[id] = "Quartz" to listOf(listOf(1))
        inQuartz {
            waitFor(REMOVE)
            gallery.stuck = true
            deleteListing()

            waitFor("Couldn't delete it. Try again.").assertIsDisplayed()
            assertNotNull(onWorkerThread { app.listings.get(id) })
            assertTrue(onWorkerThread { app.listings.photoFiles(id) }.single().isFile)
        }
    }

    @Test
    fun theCopyIconPutsTheDescriptionOnTheClipboard() {
        inQuartz {
            waitFor(hasContentDescription("Copy description")).performClick()

            waitFor("Description copied").assertIsDisplayed()
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("Clear quartz from Arkansas", clipboard.primaryClip!!.getItemAt(0).text.toString())
        }
    }

    /** Answers the storage permission request the app made, as if she tapped Allow or Don't allow. */
    private fun ActivityScenario<MainActivity>.answerPermission(granted: Boolean) {
        var request: Intent? = null
        compose.waitUntil(5_000) {
            onActivity { activity: Activity -> request = request ?: shadowOf(activity).nextStartedActivity }
            request != null
        }
        val asked = request!!.getStringArrayExtra(PERMISSION_NAMES)!!
        assertEquals(listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), asked.toList())
        if (granted) shadowOf(app).grantPermissions(*asked)
        val result = if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        val answer = Intent().putExtra(PERMISSION_NAMES, asked).putExtra(PERMISSION_RESULTS, intArrayOf(result))
        onActivity { shadowOf(it).receiveResult(request, Activity.RESULT_OK, answer) }
    }

    @Test
    @Config(sdk = [28])
    fun onAndroid9ItAsksToUseStorageFirstAndSaysSoIfRefused() {
        addPhoto(1)
        inQuartz { scenario ->
            tap(COPY)
            scenario.answerPermission(granted = false)

            waitFor("Allow storage access to copy images to the gallery").assertIsDisplayed()
            assertTrue(gallery.albums.isEmpty())

            tap(COPY)
            scenario.answerPermission(granted = true)

            waitFor(REMOVE)
            assertEquals(1, gallery.albums.size)
        }
    }

    @Test
    fun onAndroid10AndLaterItNeedsNoPermission() {
        addPhoto(1)
        inQuartz { scenario ->
            tap(COPY)

            waitFor(REMOVE)
            var asked: Intent? = null
            scenario.onActivity { activity: Activity -> asked = shadowOf(activity).nextStartedActivity }
            assertNull(asked)
        }
    }
}
