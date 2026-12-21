package com.crystallistings.app

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.concurrent.Executors

/** Integration: Copy for posting and Share photos through the real app, folders and index. */
@RunWith(AndroidJUnit4::class)
class ShareFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private lateinit var id: String

    @Before
    fun setUp() {
        forgetFileProviderRoots()
        // Off the main thread: Room won't be used on it.
        id = onWorkerThread {
            (app.listings.create(ListingForm("Quartz point", "Clear quartz from Arkansas", "24")) as SaveResult.Saved)
                .listing.id
        }
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    /** Adds a photo, its bytes standing in for the picture, as the listing's next file. */
    private fun addPhoto(bytes: ByteArray) = onWorkerThread {
        val capture = app.listings.newCapture(id).apply { writeBytes(bytes) }
        app.listings.addPhoto(id, capture)
    }

    private val folder get() = File(app.filesDir, "Crystals/${app.listings.folderPath(id)}")

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text)
    }

    private fun startedBy(scenario: ActivityScenario<MainActivity>): Intent? {
        var started: Intent? = null
        scenario.onActivity { activity: Activity -> started = shadowOf(activity).nextStartedActivity }
        return started
    }

    private fun read(uri: Uri) = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    @Test
    fun sharePhotosSendsTheListingsFilesInHerOrder() {
        addPhoto(byteArrayOf(1, 1))
        addPhoto(byteArrayOf(2, 2))
        onWorkerThread { app.listings.movePhoto(id, "02.jpg", 0) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Quartz point").performClick()
            waitFor("Share photos").performScrollTo().performClick()

            val chooser = startedBy(scenario)!!
            assertEquals(Intent.ACTION_CHOOSER, chooser.action)
            @Suppress("DEPRECATION")
            val sent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
            @Suppress("DEPRECATION")
            val uris = sent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            assertEquals(
                listOf(File(folder, "02.jpg").readBytes().toList(), File(folder, "01.jpg").readBytes().toList()),
                uris.map { read(it).toList() },
            )
        }
    }

    @Test
    fun copyForPostingPutsTheDescriptionOnTheClipboard() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz point").performClick()
            waitFor("Copy for posting").performScrollTo().performClick()

            waitFor("Description copied").assertIsDisplayed()
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("Clear quartz from Arkansas", clipboard.primaryClip!!.getItemAt(0).text.toString())
        }
    }

    @Test
    fun aListingWithNoPhotosCantBeSharedAndSaysWhy() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Quartz point").performClick()

            waitFor("Share photos").performScrollTo().assertIsNotEnabled()
            waitFor("Take photos to share them").assertIsDisplayed()
            assertEquals(null, startedBy(scenario))
        }
    }

    @Test
    fun aNewListingCantBeSharedYet() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("New listing").performClick()

            waitFor("Share photos").performScrollTo().assertIsNotEnabled()
            waitFor("Take photos to share them").assertIsDisplayed()
        }
    }
}
