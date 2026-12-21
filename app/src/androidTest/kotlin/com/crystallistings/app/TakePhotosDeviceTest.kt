package com.crystallistings.app

import android.Manifest
import android.provider.MediaStore
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a device or emulator, with the real CameraX camera: a shot lands in the listing, not the gallery. */
@RunWith(AndroidJUnit4::class)
class TakePhotosDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")

    /** Starts and ends with no listings on the phone, so other device tests see a clean app. */
    private val noListings = object : ExternalResource() {
        override fun before() = clear()
        override fun after() = clear()
        private fun clear() {
            crystals.deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.CAMERA))
        .around(noListings)
        .around(compose)

    private fun waitFor(matcher: SemanticsMatcher, timeoutMillis: Long = 10_000) {
        compose.waitUntil(timeoutMillis) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Images in MediaStore this app can see: any it had put there would be among them. */
    private fun galleryImages(): Int =
        app.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null, null, null)!!.use { it.count }

    @Test
    fun aShotIsSavedIntoTheListingFolderAndNotTheGallery() {
        val galleryBefore = galleryImages()
        compose.onNodeWithText("New listing").performClick()
        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()

        waitFor(hasContentDescription("Take photo"))
        compose.onNodeWithText("Saving to this listing · 0 photos").assertIsDisplayed()
        // Straight away, as she might: the camera may still be starting.
        compose.onNodeWithContentDescription("Take photo").performClick()
        // The editor opens on it; she keeps it as it is.
        waitFor(hasText("Photo 1 of 1"), timeoutMillis = 20_000)
        compose.onNodeWithText("Keep as is").performClick()
        waitFor(hasText("Saving to this listing · 1 photo"), timeoutMillis = 20_000)

        val photo = crystals.walk().single { it.name == "01.jpg" }
        val bytes = photo.readBytes()
        assertTrue("a real JPEG, ${bytes.size} bytes", bytes.size > 1_000 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte())
        assertTrue(File(photo.parentFile, "listing.json").readText().contains("\"01.jpg\""))
        assertEquals(galleryBefore, galleryImages())
        compose.onNodeWithContentDescription("Last photo").assertIsDisplayed()

        compose.onNodeWithText("Done").performClick()
        waitFor(hasContentDescription("Photo 1"))
        compose.onNodeWithContentDescription("Photo 1").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        waitFor(hasContentDescription("Cover of Quartz necklace"))
        compose.onNodeWithText("1 photo", substring = true).assertIsDisplayed()
    }
}
