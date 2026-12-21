package com.crystallistings.app

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/**
 * UI test on a device or emulator: Copy for posting puts the description on the real clipboard, and Share photos
 * hands the system share sheet the listing's photo and video, in order, as the original bytes through the
 * device's own FileProvider.
 */
@RunWith(AndroidJUnit4::class)
class ShareDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")
    private val photoBytes = ByteArray(4_096) { (it % 251).toByte() }
    private val videoBytes = ByteArray(512 * 1024) { (it * 7 % 253).toByte() }
    private lateinit var id: String

    /** Quartz point with a photo then a video, on the phone; the share sheet's intent caught, not shown. */
    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            id = (app.listings.create(ListingForm("Quartz point", "Clear quartz from Arkansas", "24")) as SaveResult.Saved)
                .listing.id
            app.listings.addPhoto(id, app.listings.newCapture(id).apply { writeBytes(photoBytes) })
            app.listings.addVideo(id, app.listings.newCapture(id, Shot.Video).apply { writeBytes(videoBytes) })
            Intents.init()
            Intents.intending(hasAction(Intent.ACTION_CHOOSER))
                .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        }

        override fun after() {
            Intents.release()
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
    val rules: RuleChain = RuleChain.outerRule(quartz).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openQuartz() {
        waitFor(hasText("Quartz point"))
        compose.onNodeWithText("Quartz point").performClick()
    }

    @Test
    fun copyForPostingPutsTheDescriptionOnTheClipboard() {
        openQuartz()
        waitFor(hasText("Copy for posting"))
        compose.onNodeWithText("Copy for posting").performScrollTo().performClick()

        waitFor(hasText("Description copied"))
        compose.onNodeWithText("Description copied").assertIsDisplayed()
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        var copied: String? = null
        // The clipboard may only be read by the app in front, from the main thread.
        compose.runOnUiThread { copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString() }
        assertEquals("Clear quartz from Arkansas", copied)
    }

    @Test
    fun sharePhotosSendsThePhotoAndTheOriginalVideoInOrder() {
        openQuartz()
        waitFor(hasText("Share photos"))
        compose.onNodeWithText("Share photos").performScrollTo().performClick()
        compose.waitForIdle()

        val chooser = Intents.getIntents().single { it.action == Intent.ACTION_CHOOSER }
        @Suppress("DEPRECATION")
        val sent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND_MULTIPLE, sent.action)
        assertEquals("*/*", sent.type)
        @Suppress("DEPRECATION")
        val uris = sent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        assertEquals(listOf("image/jpeg", "video/mp4"), uris.map { app.contentResolver.getType(it) })
        val shared = uris.map { uri -> app.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
        assertArrayEquals(photoBytes, shared[0])
        assertArrayEquals(videoBytes, shared[1])
    }
}
