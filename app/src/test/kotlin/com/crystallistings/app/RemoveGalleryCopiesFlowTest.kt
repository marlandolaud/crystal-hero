package com.crystallistings.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.concurrent.Executors

/**
 * Integration: Remove from phone, by hand and after an upload, takes the listing's gallery copies too. The real app,
 * folders, index and WorkManager, with the share and the gallery kept in memory.
 */
@RunWith(AndroidJUnit4::class)
class RemoveGalleryCopiesFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val remote = FakeRemoteFiles()
    private val gallery = FakeGallery()
    private lateinit var id: String

    /** Quartz necklace, one photo, with its copy in the gallery beside another listing's. */
    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        app.remoteFiles = { remote }
        app.gallery = gallery
        id = onWorkerThread {
            val made = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id
            app.listings.addPhoto(made, app.listings.newCapture(made).apply { writeBytes(byteArrayOf(1)) })
            made
        }
        gallery.albums[id] = "Quartz" to listOf(listOf(1))
        gallery.albums["other"] = "Amethyst" to listOf(listOf(2))
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    private fun waitFor(text: String): SemanticsNodeInteraction {
        val shown = hasText(text) and !isSelectable()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNode(shown)
    }

    private fun work() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("send-$id").get()

    private fun photoOnPhone() = onWorkerThread { File(app.filesDir, "Crystals/${app.listings.folderPath(id)}/01.jpg").exists() }

    private fun upload() {
        waitFor("Quartz necklace").performClick()
        waitFor("Send to share").performScrollTo().performClick()
        waitFor("New listing")
        work().forEach { WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(it.id) }
        compose.waitUntil(5_000) { work().single().state.isFinished }
        assertEquals(WorkInfo.State.SUCCEEDED, work().single().state)
    }

    private fun removeFromPhone() {
        waitFor("On share").performClick()
        waitFor("Remove from phone").performScrollTo().performClick()
        waitFor(
            "The full-size photos and videos are deleted from this phone, and so are any copies in its gallery. " +
                "They stay on the share, and thumbnails stay here.",
        ).assertIsDisplayed()
        waitFor("Remove").performClick()
        waitFor("On the share. Only thumbnails are on this phone.")
    }

    @Test
    fun removeFromPhoneDeletesTheListingsGalleryCopiesToo() {
        ActivityScenario.launch(MainActivity::class.java).use {
            upload()
            assertEquals(setOf(id, "other"), gallery.albums.keys)
            removeFromPhone()

            waitFor("Copy images to gallery")
            assertEquals(setOf("other"), gallery.albums.keys)
            assertFalse(photoOnPhone())
        }
    }

    @Test
    fun ifTheGalleryCopiesCantBeDeletedSheIsToldAndCanTryAgain() {
        ActivityScenario.launch(MainActivity::class.java).use {
            upload()
            gallery.stuck = true
            removeFromPhone()

            waitFor("Couldn't remove the images from the gallery. Try again.").assertIsDisplayed()
            assertFalse(photoOnPhone())
            gallery.stuck = false
            waitFor("Remove images from gallery").performScrollTo().performClick()

            waitFor("Copy images to gallery")
            assertEquals(setOf("other"), gallery.albums.keys)
        }
    }

    @Test
    fun theAutomaticRemovalAfterAnUploadDeletesThemToo() {
        app.settings.removeAfterUpload = true
        ActivityScenario.launch(MainActivity::class.java).use {
            upload()

            assertEquals(setOf("other"), gallery.albums.keys)
            assertFalse(photoOnPhone())
        }
    }

    @Test
    fun whenTheAutomaticRemovalCantDeleteThemTheListingSaysSoAndStillOffersTo() {
        app.settings.removeAfterUpload = true
        gallery.stuck = true
        ActivityScenario.launch(MainActivity::class.java).use {
            upload()
            assertFalse(photoOnPhone())

            waitFor("On share").performClick()
            waitFor("Remove images from gallery")
            waitFor("Its images couldn't be removed from the gallery with the rest").assertIsDisplayed()
        }
    }

    @Test
    fun aListingNotOnTheShareKeepsItsGalleryCopies() {
        val viewModel = ListingsViewModel(app.listings, gallery = gallery)

        assertFalse(kotlinx.coroutines.runBlocking { viewModel.removeFromPhone(id) })

        assertTrue(id in gallery.albums)
    }
}
