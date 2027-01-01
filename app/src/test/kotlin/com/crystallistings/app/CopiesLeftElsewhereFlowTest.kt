package com.crystallistings.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.crystallistings.app.gallery.FakeMediaStore
import com.crystallistings.app.gallery.FakePhoneStorage
import com.crystallistings.app.gallery.MediaStoreGallery
import com.crystallistings.app.gallery.allFiles
import com.crystallistings.app.gallery.sharedStorage
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.concurrent.Executors

private const val COPY = "Copy images to gallery"
private const val REMOVE = "Remove images from gallery"

/**
 * Integration: copies that aren't in the gallery folder now go with their listing all the same: those version 0.2.0
 * made in DCIM, and those in a picked folder she has since deleted. The real app and gallery on a simulated phone.
 */
@RunWith(AndroidJUnit4::class)
class CopiesLeftElsewhereFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val storage = sharedStorage()
    private val remote = FakeRemoteFiles()
    private lateinit var store: FakeMediaStore
    private lateinit var id: String

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        app.remoteFiles = { remote }
        app.gallery = MediaStoreGallery(app, { app.settings.galleryFolder }, { })
        store = FakeMediaStore.install()
        FakePhoneStorage.install()
        id = onWorkerThread {
            val made = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id
            app.listings.addPhoto(made, app.listings.newCapture(made).apply { writeBytes(byteArrayOf(1)) })
            made
        }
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

    private fun tap(text: String) = waitFor(text).performScrollTo().performClick()

    /** The copy and the record of it that version 0.2.0 left. */
    private fun copiedByAnOlderVersion() {
        store.addOwn("DCIM/Quartz/", "01.jpg")
        app.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit().putString(id, "Quartz\n01.jpg").commit()
    }

    private fun inApp(then: () -> Unit) = ActivityScenario.launch(MainActivity::class.java).use { then() }

    private fun upload() {
        waitFor("Quartz necklace").performClick()
        tap("Send to share")
        waitFor("New listing")
        fun work() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("send-$id").get()
        work().forEach { WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(it.id) }
        compose.waitUntil(5_000) { work().single().state.isFinished }
    }

    private fun removeFromPhone() {
        tap("Remove from phone")
        waitFor("Remove").performClick()
        waitFor("On the share. Only thumbnails are on this phone.")
    }

    @Test
    fun anOlderVersionsCopiesGoWithRemoveImagesFromGallery() {
        copiedByAnOlderVersion()
        inApp {
            waitFor("Quartz necklace").performClick()
            tap(REMOVE)

            waitFor(COPY)
            assertEquals(emptyList<String>(), storage.allFiles())
        }
    }

    @Test
    fun anOlderVersionsCopiesGoWithRemoveFromPhone() {
        copiedByAnOlderVersion()
        inApp {
            upload()
            waitFor("On share").performClick()
            waitFor(REMOVE)
            removeFromPhone()

            waitFor(COPY)
            assertEquals(emptyList<String>(), storage.allFiles())
        }
    }

    @Test
    fun anOlderVersionsCopiesGoWithTheAutomaticRemovalAfterAnUpload() {
        copiedByAnOlderVersion()
        app.settings.removeAfterUpload = true
        inApp {
            upload()

            assertEquals(emptyList<String>(), storage.allFiles())
        }
    }

    @Test
    fun anOlderVersionsCopiesGoWithDeleteListing() {
        copiedByAnOlderVersion()
        inApp {
            waitFor("Quartz necklace").performClick()
            waitFor(REMOVE)
            tap("Delete listing")
            waitFor("No").performClick()
            waitFor("Delete it").performClick()

            waitFor("New listing")
            assertNull(onWorkerThread { app.listings.get(id) })
            assertEquals(emptyList<String>(), storage.allFiles())
        }
    }

    @Test
    fun aListingWhosePickedFolderWasDeletedCanBeRemovedFromThePhone() {
        val shop = File(storage, "For sale").apply { mkdirs() }
        app.settings.galleryFolder = FakePhoneStorage.tree("For sale").toString()
        onWorkerThread { app.gallery.copy(id, "Quartz", app.listings.photoFiles(id)) }
        listOf("Quartz/01.jpg", "Quartz").forEach { assertEquals(true, File(shop, it).delete()) }
        shop.delete()
        inApp {
            upload()
            waitFor("On share").performClick()
            waitFor(COPY)
            removeFromPhone()

            waitFor(COPY)
        }
    }
}
