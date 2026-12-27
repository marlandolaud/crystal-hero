package com.crystallistings.app

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors

/**
 * Integration: reposting a listing whose full-size files have left the phone, through the real app, folders and
 * index, with the share and the gallery kept in memory. Copy images to gallery brings them back first, then copies them.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RepostFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val remote = FakeRemoteFiles()
    private val gallery = FakeGallery()
    private lateinit var id: String

    /** The bytes of the listing's two photos, as taken. */
    private val taken = listOf(byteArrayOf(1, 1, 1), byteArrayOf(2, 2))

    /** Quartz necklace, with two photos, sent to the share and then removed from the phone. */
    @Before
    fun setUp() {
        app.gallery = gallery
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        app.remoteFiles = { remote }
        // Off the main thread: Room won't be used on it.
        onWorkerThread {
            id = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id
            taken.forEach { bytes -> app.listings.addPhoto(id, app.listings.newCapture(id).apply { writeBytes(bytes) }) }
            app.shareUpload.send(id, remote)
            app.listings.removeFromPhone(id) { _, into -> into.writeBytes(byteArrayOf(9)) }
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

    private val folder get() = File(app.filesDir, "Crystals/${app.listings.folderPath(id)}")

    /** The listing's full-size files on the phone, by name. */
    private fun fullSize() = listOf("01.jpg", "02.jpg").filter { File(folder, it).exists() }

    /** Waits for the listing's files to be in the gallery, and returns them, by their bytes. */
    private fun copied(): List<List<Byte>> {
        compose.waitUntil(5_000) {
            // The download finishes on the main thread, which Robolectric runs only when asked.
            shadowOf(Looper.getMainLooper()).idle()
            shown("Remove images from gallery")
        }
        return gallery.albums.getValue(id).second
    }

    /** Opens the listing, which shows only thumbnails, and taps Copy images to gallery. */
    private fun openAndCopy() {
        waitFor("Quartz necklace").performClick()
        waitFor("On the share. Only thumbnails are on this phone.")
        waitFor("Copy images to gallery").performScrollTo().performClick()
    }

    @Test
    fun copyingBringsTheFilesBackFromTheShareThenCopiesThemInHerOrder() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndCopy()

            assertEquals(taken.map { it.toList() }, copied())
            assertEquals(listOf("01.jpg", "02.jpg"), fullSize())
            assertEquals(ListingStatus.Uploaded, onWorkerThread { app.listings.get(id)!!.status })
            waitFor("On share").assertIsDisplayed()
        }
    }

    @Test
    fun whileTheFilesComeBackItSaysHowFarAlongAndCopyingIsOff() {
        remote.holdReads()
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndCopy()

            waitFor("Downloading from the share · 0 of 2").assertIsDisplayed()
            waitFor("Copy images to gallery").assertIsNotEnabled()
            remote.release()

            assertEquals(2, copied().size)
        }
    }

    @Test
    fun aShareThatCantBeReachedSaysSoAndTryAgainCopiesOnceItCan() {
        remote.unreachable = true
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndCopy()

            waitFor("Couldn't reach the share. Check you're on home Wi-Fi, then try again.").assertIsDisplayed()
            assertTrue(gallery.albums.isEmpty())
            assertEquals(emptyList<String>(), fullSize())

            remote.unreachable = false
            waitFor("Try again").performClick()

            assertEquals(taken.map { it.toList() }, copied())
        }
    }

    @Test
    fun aFileThatComesDownTheWrongSizeIsNotCopiedAndSaysWhich() {
        remote.shortReads = true
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndCopy()

            waitFor("Couldn't download: 01.jpg came down as 2 bytes, not 3").assertIsDisplayed()
            assertTrue(gallery.albums.isEmpty())
            assertEquals(emptyList<String>(), fullSize())
        }
    }

    @Test
    fun withTheShareNotSetUpItSaysToSetItUp() {
        app.settings.samba = SambaSettings()
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndCopy()

            waitFor("Set up the share in Settings first").assertIsDisplayed()
            assertTrue(gallery.albums.isEmpty())
        }
    }

    @Test
    fun aListingWhoseFilesAreOnThePhoneIsCopiedWithoutGoingToTheShare() {
        onWorkerThread { File(folder, ".thumbs").listFiles()!!.forEach { it.delete() } }
        taken.forEachIndexed { i, bytes -> File(folder, "0${i + 1}.jpg").writeBytes(bytes) }
        remote.unreachable = true
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Copy images to gallery").performScrollTo().performClick()

            assertEquals(taken.map { it.toList() }, copied())
        }
    }

    @Test
    fun onceBackOnThePhoneItCanBeRemovedAgain() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openAndCopy()
            copied()

            waitFor("Remove from phone").performScrollTo().performClick()
            waitFor("Remove").performClick()

            waitFor("On the share. Only thumbnails are on this phone.").assertIsDisplayed()
            assertEquals(emptyList<String>(), fullSize())
            assertTrue(gallery.albums.isEmpty())
            waitFor("Copy images to gallery")
        }
    }

    @Test
    fun copiesAreRemovedFromTheGalleryWithoutBringingAnythingBack() {
        gallery.albums[id] = "Quartz" to taken.map { it.toList() }
        remote.unreachable = true
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Remove images from gallery").performScrollTo().performClick()

            waitFor("Copy images to gallery")
            assertTrue(gallery.albums.isEmpty())
            assertEquals(emptyList<String>(), fullSize())
        }
    }

    @Test
    fun aDownloadCutShortLeavesNothingToEditOrAddUntilEveryFileIsBack() {
        // As when she leaves the listing while its files are coming back: the first is back, the second isn't.
        File(folder, "01.jpg").writeBytes(taken[0])
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()

            waitFor("On the share. Only thumbnails are on this phone.").assertIsDisplayed()
            assertFalse(shown("Take photos"))
            waitFor("Copy images to gallery").performScrollTo().performClick()

            assertEquals(taken.map { it.toList() }, copied())
            waitFor("Take photos").assertIsDisplayed()
        }
    }
}
