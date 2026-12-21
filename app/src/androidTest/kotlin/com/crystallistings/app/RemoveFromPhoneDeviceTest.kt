package com.crystallistings.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

/**
 * UI test on a device or emulator: Remove from phone on a listing already on the share deletes its full-size photo
 * and leaves a real, small thumbnail made by Android's own image decoding.
 */
@RunWith(AndroidJUnit4::class)
class RemoveFromPhoneDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")
    private lateinit var id: String

    /** Quartz necklace with one 1600×1200 photo, marked on the share; nothing left after. */
    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            id = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id
            val capture = app.listings.newCapture(id)
            val photo = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
            capture.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            app.listings.addPhoto(id, capture)
            app.listings.markUploaded(id, Instant.now())
        }

        override fun after() = clear()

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
    val rules: RuleChain = RuleChain.outerRule(quartz).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun removeFromPhoneLeavesOnlyASmallThumbnail() {
        waitFor(hasText("Quartz necklace"))
        compose.onNodeWithText("Quartz necklace").performClick()
        waitFor(hasText("Remove from phone"))
        compose.onNodeWithText("Remove from phone").performScrollTo().performClick()
        waitFor(hasText("Remove"))
        compose.onNodeWithText("Remove").performClick()

        waitFor(hasText("On the share. Only thumbnails are on this phone."))
        compose.onNodeWithText("On the share. Only thumbnails are on this phone.").assertIsDisplayed()
        val folder = File(crystals, app.listings.folderPath(id))
        assertFalse(File(folder, "01.jpg").exists())
        val thumb = BitmapFactory.decodeFile(File(folder, ".thumbs/01.jpg.jpg").path)
        assertTrue("${thumb.width}×${thumb.height}", thumb.width <= 512 && thumb.width * 3 == thumb.height * 4)
        assertTrue(File(folder, "listing.json").exists())
    }
}
