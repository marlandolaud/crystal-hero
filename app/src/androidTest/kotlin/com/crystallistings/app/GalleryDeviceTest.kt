package com.crystallistings.app

import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * UI test on a device or emulator: Copy images to gallery puts the listing's photo and video in the phone's real
 * MediaStore, in order and as the original bytes, and Remove images from gallery takes them out; the copy icon puts
 * the description on the real clipboard.
 */
@RunWith(AndroidJUnit4::class)
class GalleryDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")
    private val photoBytes = ByteArray(4_096) { (it % 251).toByte() }
    private val videoBytes = ByteArray(512 * 1024) { (it * 7 % 253).toByte() }
    private lateinit var id: String

    /** Quartz point with a photo then a video, on the phone, and nothing of the app's in the gallery. */
    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            id = (app.listings.create(ListingForm("Quartz point", "Clear quartz from Arkansas", "24")) as SaveResult.Saved)
                .listing.id
            app.listings.addPhoto(id, app.listings.newCapture(id).apply { writeBytes(photoBytes) })
            app.listings.addVideo(id, app.listings.newCapture(id, Shot.Video).apply { writeBytes(videoBytes) })
        }

        override fun after() {
            clear()
        }

        private fun clear() {
            WorkManager.getInstance(app).cancelAllWork().result.get()
            app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
            encryptedPrefs(app).edit().clear().commit()
            crystals.deleteRecursively()
            clearGallery(app)
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(quartz).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openQuartz() {
        waitFor(hasText("Quartz point"))
        compose.onNodeWithText("Quartz point").performClick()
    }

    private fun tap(text: String) {
        waitFor(hasText(text) and isEnabled())
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    @Test
    fun theCopyIconPutsTheDescriptionOnTheClipboard() {
        openQuartz()
        waitFor(hasContentDescription("Copy description"))
        compose.onNodeWithContentDescription("Copy description").performScrollTo().performClick()

        waitFor(hasText("Description copied"))
        compose.onNodeWithText("Description copied").assertIsDisplayed()
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        var copied: String? = null
        // The clipboard may only be read by the app in front, from the main thread.
        compose.runOnUiThread { copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString() }
        assertEquals("Clear quartz from Arkansas", copied)
    }

    @Test
    fun thePhotoAndTheOriginalVideoGoIntoTheGalleryInOrderAndComeOutAgain() {
        openQuartz()
        tap("Copy images to gallery")
        waitFor(hasText("Remove images from gallery"))

        val copies = galleryCopies(app)
        val album = "${LocalDate.now()} Clear quartz from Arkansas"
        assertEquals(listOf(album, album), copies.map { it.album })
        assertEquals(listOf("Pictures/$album/", "Pictures/$album/"), copies.map { it.folder })
        assertEquals(listOf("01.jpg" to "image/jpeg", "02.mp4" to "video/mp4"), copies.map { it.name to it.type })
        assertArrayEquals(photoBytes, copies[0].bytes)
        assertArrayEquals(videoBytes, copies[1].bytes)
        // For a picker showing the newest first.
        assertTrue(copies[0].added > copies[1].added)

        tap("Remove images from gallery")
        waitFor(hasText("Copy images to gallery"))

        assertEquals(0, galleryCopies(app).size)
        assertEquals(listOf(true, true), app.listings.photoFiles(id).map { it.isFile })
    }

    @Test
    fun aFolderNamedInAnyScriptIsFoundAgainAndTwoListingsNeverShareIt() {
        val files = app.listings.photoFiles(id)
        app.gallery.copy(id, "2026-12-27 Cuarzo rosé 水晶 💎", files)
        app.gallery.copy("other", "2026-12-27 Cuarzo rosé 水晶 💎", files)

        assertEquals(4, galleryCopies(app).size)
        assertEquals(2, galleryCopies(app).map { it.folder }.distinct().size)
        app.gallery.remove(id)
        assertFalse(app.gallery.has(id))
        assertTrue(app.gallery.has("other"))
        assertEquals(2, galleryCopies(app).size)
    }

    @Test
    fun copiesInTheTrashOfHerGalleryAppAreNotInTheGallery() {
        app.gallery.copy(id, "Quartz", app.listings.photoFiles(id))
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        galleryCopies(app).forEach {
            val trashed = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }
            app.contentResolver.update(ContentUris.withAppendedId(files, it.added), trashed, null, null)
        }

        assertFalse(app.gallery.has(id))
    }

    @Test
    fun aHalfWrittenFileLeftWhenTheAppWasKilledIsDeletedToo() {
        // As a copy killed partway leaves things: whose folder it is noted, and a file in it still pending.
        app.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit().putString(id, "Quartz\n01.jpg").commit()
        val left = app.contentResolver.insert(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "01.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Quartz/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        )!!
        fun there() = app.contentResolver.query(left, null, null, null, null)!!.use { it.count }
        assertEquals(1, there())
        assertFalse(app.gallery.has(id))

        app.gallery.remove(id)

        assertEquals(0, there())
    }
}
