package com.crystallistings.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors

/**
 * Integration: Remove from phone through the real app, folders, index and WorkManager (its test driver standing in
 * for the network), with the share kept in memory: automatically after a verified upload, or when she taps it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RemoveFromPhoneFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val remote = FakeRemoteFiles()
    private lateinit var id: String

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        app.remoteFiles = { remote }
        // Off the main thread: Room won't be used on it.
        id = onWorkerThread { (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id }
        onWorkerThread {
            repeat(2) {
                val capture = app.listings.newCapture(id)
                val photo = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
                capture.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                app.listings.addPhoto(id, capture)
            }
        }
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    /** Waits for [text] to show, and returns it; never a Listings filter chip, which may say On share too. */
    private fun waitFor(text: String): SemanticsNodeInteraction {
        val shown = hasText(text) and !isSelectable()
        compose.waitUntil(5_000) { compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(shown)
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun work() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("send-$id").get()

    private fun network() = WorkManagerTestInitHelper.getTestDriver(app)!!

    private val folder get() = File(app.filesDir, "Crystals/${app.listings.folderPath(id)}")

    /** The listing's full-size files on the phone, by name. */
    private fun fullSize() = listOf("01.jpg", "02.jpg").filter { File(folder, it).exists() }

    /** Its thumbnails on the phone, by name. */
    private fun thumbnails() = File(folder, ".thumbs").list().orEmpty().sorted()

    /** Opens the listing, taps Send to share, and lets it go as on Wi-Fi; returns once the try has finished. */
    private fun sendAndUpload() {
        waitFor("Quartz necklace").performClick()
        waitFor("Send to share").performScrollTo().performClick()
        waitFor("New listing")
        work().forEach { network().setAllConstraintsMet(it.id) }
        compose.waitUntil(5_000) { work().single().state.isFinished }
    }

    @Test
    fun withRemoveAfterUploadOnOnlyThumbnailsStayOnceItIsVerified() {
        app.settings.removeAfterUpload = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendAndUpload()

            waitFor("On share").assertIsDisplayed()
            assertEquals(WorkInfo.State.SUCCEEDED, work().single().state)
            assertEquals(emptyList<String>(), fullSize())
            assertEquals(listOf("01.jpg.jpg", "02.jpg.jpg"), thumbnails())
            assertEquals(3, remote.files.size)
            assertEquals(ListingStatus.Uploaded, onWorkerThread { app.listings.get(id)!!.status })
        }
    }

    @Test
    fun onceItsFilesHaveLeftThePhoneCopyToGalleryStaysOnToBringThemBack() {
        app.settings.removeAfterUpload = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendAndUpload()
            waitFor("On share")

            waitFor("Quartz necklace").performClick()

            waitFor("Copy images to gallery").performScrollTo().assertIsEnabled()
            assertFalse(shown("Its photos are on the share, not this phone"))
        }
    }

    @Test
    fun withRemoveAfterUploadOffTheFilesStay() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendAndUpload()

            waitFor("On share")
            assertEquals(listOf("01.jpg", "02.jpg"), fullSize())
            assertEquals(emptyList<String>(), thumbnails())
        }
    }

    @Test
    fun filesAreNeverRemovedWhenTheUploadFails() {
        app.settings.removeAfterUpload = true
        remote.refused = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendAndUpload()

            waitFor("Couldn't send: Wrong username or password")
            assertEquals(listOf("01.jpg", "02.jpg"), fullSize())
            assertEquals(emptyList<String>(), thumbnails())
        }
    }

    @Test
    fun aListingOnTheShareOffersRemoveFromPhoneAndOnlyThumbnailsStayOnceSheConfirms() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendAndUpload()
            waitFor("On share").performClick()

            waitFor("Remove from phone").performScrollTo().performClick()
            waitFor("Remove").performClick()

            waitFor("On the share. Only thumbnails are on this phone.").assertIsDisplayed()
            assertFalse(shown("Remove from phone"))
            assertEquals(emptyList<String>(), fullSize())
            assertEquals(listOf("01.jpg.jpg", "02.jpg.jpg"), thumbnails())
        }
    }

    @Test
    fun cancellingRemoveFromPhoneKeepsTheFiles() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendAndUpload()
            waitFor("On share").performClick()

            waitFor("Remove from phone").performScrollTo().performClick()
            waitFor("Cancel").performClick()

            assertEquals(listOf("01.jpg", "02.jpg"), fullSize())
            assertTrue(shown("Remove from phone"))
        }
    }

    @Test
    fun aListingOnlyOnThePhoneIsNotOfferedRemoveFromPhone() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Send to share")

            assertFalse(shown("Remove from phone"))
        }
    }

    @Test
    fun aListingWaitingToBeSentIsNotOfferedRemoveFromPhone() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Send to share").performScrollTo().performClick()
            waitFor("Waiting for home Wi-Fi").performClick()
            waitFor("Take photos")

            assertFalse(shown("Remove from phone"))
        }
    }

    @Test
    fun withHomeWiFiOnlyAnUploadStartedOnMobileDataWaitsAndGoesOnceOnWiFi() {
        app.settings.homeWifiOnly = true
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Send to share").performScrollTo().performClick()

            // On mobile data the Wi-Fi-only (unmetered) constraint isn't met: nothing goes.
            waitFor("Waiting for home Wi-Fi").assertIsDisplayed()
            assertEquals(NetworkType.UNMETERED, work().single().constraints.requiredNetworkType)
            assertTrue(remote.files.isEmpty())

            // On Wi-Fi.
            network().setAllConstraintsMet(work().single().id)

            waitFor("On share").assertIsDisplayed()
            assertEquals(3, remote.files.size)
        }
    }

    @Test
    fun aListingNotOnTheShareCantBeRemovedAndKeepsItsFiles() {
        val viewModel = ListingsViewModel(app.listings)

        val removed = kotlinx.coroutines.runBlocking { viewModel.removeFromPhone(id) }

        assertFalse(removed)
        assertEquals(listOf("01.jpg", "02.jpg"), fullSize())
        assertTrue(kotlinx.coroutines.runBlocking { viewModel.onPhone(id) })
    }

    @Test
    fun aListingOpenWhileItsFilesAreRemovedAfterUploadShowsTheThumbnails() {
        app.settings.removeAfterUpload = true
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Send to share").performScrollTo().performClick()
            waitFor("Waiting for home Wi-Fi").performClick()
            waitFor("Take photos")

            work().forEach { network().setAllConstraintsMet(it.id) }

            waitFor("On the share. Only thumbnails are on this phone.").assertIsDisplayed()
            waitFor("On share").assertIsDisplayed()
            assertFalse(shown("Remove from phone"))
        }
    }
}
