package com.crystallistings.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.SambaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Integration: Rebuild from share on a new phone, through the real app, folders, index and thumbnail maker, with
 * the share kept in memory.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RebuildFromShareFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private val remote = FakeRemoteFiles()

    private val amethyst = "2026/2026-12-18_amethyst-cluster_e5f6"

    /** A real photo, 640 by 480, as the camera would have taken it. */
    private val photo: ByteArray = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
            .compress(Bitmap.CompressFormat.JPEG, 90, out)
    }.toByteArray()

    /** On the share: Amethyst cluster, sent from the old phone, and a folder whose upload never finished. */
    @Before
    fun setUp() {
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        app.remoteFiles = { remote }
        remote.files["$amethyst/01.jpg"] = photo
        remote.files["$amethyst/listing.json"] =
            """
            {"id": "e5f6", "title": "Amethyst cluster", "description": "Deep purple", "price": 35,
             "createdAt": "2026-12-18T17:00:00Z", "photos": ["01.jpg"], "status": "uploaded",
             "uploadedAt": "2026-12-19T10:00:00Z"}
            """.trimIndent().encodeToByteArray()
        remote.files["2025/2025-11-02_half-sent_x9y8/01.jpg"] = photo
    }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        val shown = hasText(text) and !isSelectable()
        compose.waitUntil(10_000) { compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(shown)
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Test connection")
    }

    private fun rebuild() = compose.onNodeWithText("Rebuild from share").performScrollTo().performClick()

    @Test
    fun listingsOnTheShareComeBackOnShareWithThumbnailsAndIncompleteFoldersAreCounted() {
        openSettings()

        rebuild()

        waitFor("Added 1 listing from the share · Skipped 1 incomplete folder").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to listings").performScrollTo().performClick()
        waitFor("Amethyst cluster").assertIsDisplayed()
        compose.onNodeWithText("Dec 18 · 1 photo").assertIsDisplayed()
        waitFor("On share").assertIsDisplayed()
        val folder = File(app.filesDir, "Crystals/$amethyst")
        assertFalse(File(folder, "01.jpg").exists())
        val thumbnail = BitmapFactory.decodeFile(File(folder, ".thumbs/01.jpg.jpg").path)
        assertEquals(true, thumbnail.width < 640)
    }

    @Test
    fun runningItAgainAddsNothingTwice() {
        openSettings()
        rebuild()
        waitFor("Added 1 listing from the share · Skipped 1 incomplete folder")

        rebuild()

        waitFor("No new listings on the share · Skipped 1 incomplete folder").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to listings").performScrollTo().performClick()
        waitFor("Amethyst cluster")
        assertEquals(1, compose.onAllNodes(hasText("Amethyst cluster")).fetchSemanticsNodes().size)
    }

    @Test
    fun withNoShareSetUpItSaysToEnterOneFirst() {
        app.settings.samba = SambaSettings()
        openSettings()

        rebuild()

        waitFor("Enter the server and share first").assertIsDisplayed()
    }

    @Test
    fun aShareThatCantBeReachedSaysSoAndItCanBeTriedAgain() {
        remote.unreachable = true
        openSettings()

        rebuild()

        waitFor("Couldn't reach the share. Check you're on home Wi-Fi, then try again.").assertIsDisplayed()
        remote.unreachable = false
        rebuild()
        waitFor("Added 1 listing from the share · Skipped 1 incomplete folder").assertIsDisplayed()
    }

    @Test
    fun whileItRunsItCountsTheFoldersAndCantBeStartedTwice() {
        remote.holdReads()
        openSettings()

        rebuild()

        waitFor("Rebuilding · 0 of 2").assertIsDisplayed()
        compose.onNodeWithText("Rebuild from share").assertIsNotEnabled()
        remote.release()
        waitFor("Added 1 listing from the share · Skipped 1 incomplete folder")
        compose.onNodeWithText("Rebuild from share").assertIsEnabled()
    }
}
