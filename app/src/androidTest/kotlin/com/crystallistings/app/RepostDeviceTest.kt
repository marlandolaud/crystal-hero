package com.crystallistings.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.crystallistings.app.editor.writeThumbnail
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * UI test on a device or emulator: a listing whose photo and video have left the phone (real thumbnails left in
 * their place) is reposted. Copy images to gallery brings the original bytes back from the share, kept in memory
 * here, and puts them in the phone's real gallery.
 */
@RunWith(AndroidJUnit4::class)
class RepostDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")
    private val photoBytes = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
            .compress(Bitmap.CompressFormat.JPEG, 90, out)
    }.toByteArray()
    private val videoBytes = ByteArray(512 * 1024) { (it * 7 % 253).toByte() }
    private val remote = MemoryShare()
    private val realRemoteFiles = app.remoteFiles
    private lateinit var id: String

    /** Quartz point, sent to the share and removed from the phone. */
    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
            app.remoteFiles = { remote }
            id = (app.listings.create(ListingForm("Quartz point")) as SaveResult.Saved).listing.id
            app.listings.addPhoto(id, app.listings.newCapture(id).apply { writeBytes(photoBytes) })
            app.listings.addVideo(id, app.listings.newCapture(id, Shot.Video).apply { writeBytes(videoBytes) })
            app.shareUpload.send(id, remote)
            app.listings.removeFromPhone(id, ::writeThumbnail)
        }

        override fun after() {
            app.remoteFiles = realRemoteFiles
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

    @Test
    fun copyingToTheGalleryBringsTheOriginalsBackFromTheShareInOrder() {
        waitFor(hasText("Quartz point"))
        compose.onNodeWithText("Quartz point").performClick()
        waitFor(hasText("On the share. Only thumbnails are on this phone."))
        compose.onNodeWithText("Copy images to gallery").performScrollTo().performClick()

        waitFor(hasText("Remove images from gallery"))
        val copies = galleryCopies(app)
        assertEquals(listOf("image/jpeg", "video/mp4"), copies.map { it.type })
        assertArrayEquals(photoBytes, copies[0].bytes)
        assertArrayEquals(videoBytes, copies[1].bytes)
    }
}
