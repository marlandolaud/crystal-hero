package com.crystallistings.app

import android.content.Context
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
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/**
 * UI test on a device or emulator: Send to share queues the listing with the real WorkManager. The share is set to
 * a port nothing listens on, so the listing waits for the server.
 */
@RunWith(AndroidJUnit4::class)
class SendToShareDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")

    /** Quartz necklace with one photo and a share that can't be reached; nothing queued or left after. */
    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            app.settings.samba = SambaSettings("10.0.2.2:1", "media", "Crystals", "crystal", "secret")
            val id = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id
            val capture = app.listings.newCapture(id).apply { writeBytes(byteArrayOf(-1, -40, -1, -39)) }
            app.listings.addPhoto(id, capture)
        }

        override fun after() = clear()

        private fun clear() {
            WorkManager.getInstance(app).cancelAllWork().result.get()
            WorkManager.getInstance(app).pruneWork().result.get()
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
    fun sendToShareQueuesTheListingAndItWaitsForTheServer() {
        waitFor(hasText("Quartz necklace"))
        compose.onNodeWithText("Quartz necklace").performClick()
        waitFor(hasText("Send to share"))
        compose.onNodeWithText("Send to share").performScrollTo().performClick()

        waitFor(hasText("Waiting for home Wi-Fi"))
        compose.onNodeWithText("Waiting for home Wi-Fi").assertIsDisplayed()
        val queued = WorkManager.getInstance(app).getWorkInfosByTag("send-to-share").get()
        assertEquals(1, queued.size)
        assertEquals(false, queued.single().state.isFinished)
    }
}
