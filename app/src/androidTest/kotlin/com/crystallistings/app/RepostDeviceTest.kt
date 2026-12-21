package com.crystallistings.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.SemanticsMatcher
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
import com.crystallistings.app.editor.writeThumbnail
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.RemoteFiles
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
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * UI test on a device or emulator: a listing whose photo and video have left the phone (real thumbnails left in
 * their place) is reposted. Share photos brings the original bytes back from the share, kept in memory here, and
 * hands them to the system share sheet through the device's own FileProvider.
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

    /** Quartz point, sent to the share and removed from the phone; the share sheet's intent caught, not shown. */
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
            Intents.init()
            Intents.intending(hasAction(Intent.ACTION_CHOOSER))
                .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        }

        override fun after() {
            Intents.release()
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
    val rules: RuleChain = RuleChain.outerRule(quartz).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun sharePhotosBringsTheOriginalsBackFromTheShareAndSendsThemInOrder() {
        waitFor(hasText("Quartz point"))
        compose.onNodeWithText("Quartz point").performClick()
        waitFor(hasText("On the share. Only thumbnails are on this phone."))
        compose.onNodeWithText("Share photos").performScrollTo().performClick()

        compose.waitUntil(15_000) { Intents.getIntents().any { it.action == Intent.ACTION_CHOOSER } }
        val chooser = Intents.getIntents().single { it.action == Intent.ACTION_CHOOSER }
        @Suppress("DEPRECATION")
        val sent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        @Suppress("DEPRECATION")
        val uris = sent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        assertEquals(listOf("image/jpeg", "video/mp4"), uris.map { app.contentResolver.getType(it) })
        val shared = uris.map { uri -> app.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
        assertArrayEquals(photoBytes, shared[0])
        assertArrayEquals(videoBytes, shared[1])
    }

    /** The share, kept in memory. */
    private class MemoryShare : RemoteFiles {
        private val files = ConcurrentHashMap<String, ByteArray>()

        override fun makeFolders(path: String) = Unit

        override fun write(path: String, from: InputStream) {
            files[path] = from.readBytes()
        }

        override fun read(path: String, into: OutputStream) = into.write(checkNotNull(files[path]) { "No file $path" })

        override fun size(path: String): Long? = files[path]?.size?.toLong()

        override fun rename(from: String, to: String) {
            files[to] = checkNotNull(files.remove(from))
        }

        override fun delete(path: String) {
            files.remove(path)
        }
    }
}
