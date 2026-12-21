package com.crystallistings.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.SambaSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * UI test on a device or emulator: a new phone gets its listings back from the share (kept in memory here) with
 * Rebuild from share in Settings, thumbnails made on the device from a real photo and video.
 */
@RunWith(AndroidJUnit4::class)
class RebuildFromShareDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")
    private val remote = MemoryShare()
    private val realRemoteFiles = app.remoteFiles
    private val amethyst = "2026/2026-12-18_amethyst-cluster_e5f6"

    private val photoBytes = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
            .compress(Bitmap.CompressFormat.JPEG, 90, out)
    }.toByteArray()

    /** An empty phone, set up for a share holding Amethyst cluster and a folder whose upload never finished. */
    private val newPhone = object : ExternalResource() {
        override fun before() {
            clear()
            app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
            app.remoteFiles = { remote }
            remote.files["$amethyst/01.jpg"] = photoBytes
            remote.files["$amethyst/listing.json"] =
                """
                {"id": "e5f6", "title": "Amethyst cluster", "description": "Deep purple", "price": 35,
                 "createdAt": "2026-12-18T17:00:00Z", "photos": ["01.jpg"], "status": "uploaded",
                 "uploadedAt": "2026-12-19T10:00:00Z"}
                """.trimIndent().encodeToByteArray()
            remote.files["2025/2025-11-02_half-sent_x9y8/01.jpg"] = photoBytes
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
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(newPhone).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun rebuildFromShareBringsTheListingBackOnShareWithAThumbnail() {
        waitFor(hasText("No listings yet", substring = true))
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Rebuild from share").performScrollTo().performClick()

        waitFor(hasText("Added 1 listing from the share · Skipped 1 incomplete folder"))
        compose.onNodeWithContentDescription("Back to listings").performScrollTo().performClick()
        waitFor(hasText("Amethyst cluster"))
        waitFor(hasText("On share") and !isSelectable())

        val folder = File(crystals, amethyst)
        assertFalse(File(folder, "01.jpg").exists())
        val thumbnail = BitmapFactory.decodeFile(File(folder, ".thumbs/01.jpg.jpg").path)
        assertTrue(thumbnail.width < 800)
    }
}
