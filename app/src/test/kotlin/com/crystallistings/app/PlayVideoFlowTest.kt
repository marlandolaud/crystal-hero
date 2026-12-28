package com.crystallistings.app

import android.Manifest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Instant
import kotlin.concurrent.thread

/** Integration: playing a listing's videos through the real app, folders and index, with a fake camera and player. */
@RunWith(AndroidJUnit4::class)
class PlayVideoFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private val camera = FakeCamera()
    private val players = mutableListOf<FakePlayer>()

    @Before
    fun useFakes() {
        app.cameraFactory = { camera }
        app.playerFactory = { FakePlayer().also { players += it } }
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text)
    }

    private fun waitForDescription(description: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithContentDescription(description)
    }

    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    /** The camera on a new listing, in Video mode, with one video recorded. */
    private fun recordOne() {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitForDescription("Take photo")
        compose.onNodeWithText("Video").performClick()
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording").performClick()
        waitFor("Saving to this listing · 0 photos, 1 video")
    }

    /** The player, opened from the listing's grid and playing. */
    private fun playFromTheGrid() {
        recordOne()
        compose.onNodeWithText("Done").performClick()
        waitForDescription("Video 1").performScrollTo().performClick()
        waitForDescription("Pause")
    }

    private fun listingFolder() = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!

    @Test
    fun aVideoInTheListingPlaysAndBackReturnsToTheListing() {
        playFromTheGrid()

        assertEquals(File(listingFolder(), "01.mp4"), players.single().file)
        compose.onNodeWithText("Keep as is").assertDoesNotExist()
        back()

        waitForDescription("Video 1").assertIsDisplayed()
        assertTrue(players.single().released)
    }

    @Test
    fun theCloseButtonLeavesThePlayerAndStopsIt() {
        playFromTheGrid()

        compose.onNodeWithContentDescription("Close video").performClick()

        waitForDescription("Video 1").assertIsDisplayed()
        assertTrue(players.single().released)
    }

    @Test
    fun theCamerasLastVideoPlaysAndBackReturnsToVideoMode() {
        recordOne()

        waitForDescription("Last video").performClick()
        waitForDescription("Pause")
        assertEquals(File(listingFolder(), "01.mp4"), players.single().file)
        back()

        waitForDescription("Start recording").assertIsDisplayed()
        compose.onNodeWithText("Video").assertIsSelected()
        assertTrue(players.single().released)
    }

    @Test
    fun theLastVideoDoesNothingWhileAnotherIsRecording() {
        recordOne()
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording")

        compose.onNodeWithContentDescription("Last video").performClick()

        compose.onNodeWithContentDescription("Stop recording").assertIsDisplayed()
        assertEquals(emptyList<FakePlayer>(), players)
    }

    @Test
    fun theLastVideoDoesNothingWhileAnotherIsBeingSaved() {
        recordOne()
        val saving = CompletableDeferred<Unit>().also { camera.saving = it }
        waitForDescription("Start recording").performClick()
        waitForDescription("Stop recording").performClick()

        compose.onNodeWithContentDescription("Last video").performClick()
        saving.complete(Unit)

        waitFor("Saving to this listing · 0 photos, 2 videos").assertIsDisplayed()
        assertEquals(emptyList<FakePlayer>(), players)
    }

    @Test
    fun theLastShotDoesNothingWhenItIsAPhoto() {
        recordOne()
        compose.onNodeWithText("Photo").performClick()
        waitForDescription("Take photo").performClick()
        waitFor("Keep as is").performClick()

        waitForDescription("Last photo").performClick()

        waitForDescription("Take photo").assertIsDisplayed()
        assertEquals(emptyList<FakePlayer>(), players)
    }

    /** The screen fades out as it closes; an older video's sound mustn't play on meanwhile. */
    @Test
    fun closingItStopsItAtOnceNotAfterTheScreenHasFaded() {
        playFromTheGrid()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithContentDescription("Close video").performClick()

        assertEquals(false, players.single().playing)
        assertEquals(false, players.single().released)
    }

    @Test
    fun backStopsItAtOnceToo() {
        playFromTheGrid()
        compose.mainClock.autoAdvance = false

        back()

        assertEquals(false, players.single().playing)
        assertEquals(false, players.single().released)
    }

    @Test
    fun tappingCloseTwiceStillReturnsToTheListing() {
        playFromTheGrid()
        compose.mainClock.autoAdvance = false

        repeat(2) { compose.onNodeWithContentDescription("Close video").performClick() }
        compose.mainClock.autoAdvance = true

        waitForDescription("Video 1").assertIsDisplayed()
        compose.onNodeWithText("New listing").assertDoesNotExist()
    }

    @Test
    fun leavingTheAppPausesItAndItStaysPausedOnReturn() {
        playFromTheGrid()
        compose.runOnUiThread { players.single().runTo(5_300) }

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(false, players.single().playing)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitForDescription("Play").assertIsDisplayed()
        waitFor("0:05").assertIsDisplayed()
        assertEquals(false, players.single().playing)
    }

    @Test
    fun turningThePhoneKeepsThePlaceAndGoesOnPlaying() {
        playFromTheGrid()
        compose.runOnUiThread { players.single().runTo(5_300) }

        compose.activityRule.scenario.recreate()

        waitForDescription("Pause")
        assertEquals(2, players.size)
        assertTrue(players.first().released)
        assertEquals(5_300L, players.last().position)
        assertEquals(true, players.last().playing)
    }

    @Test
    fun turningThePhoneWhilePausedKeepsItPaused() {
        playFromTheGrid()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Position").performSemanticsAction(SemanticsActions.SetProgress) { it(12_000f) }

        compose.activityRule.scenario.recreate()

        waitForDescription("Play")
        waitFor("0:12")
        assertEquals(12_000L, players.last().position)
        assertEquals(false, players.last().playing)
    }

    @Test
    fun onceRemovedFromThePhoneAVideosThumbnailOpensNothing() {
        recordOne()
        compose.onNodeWithText("Done").performClick()
        waitForDescription("Video 1")
        back()
        waitFor("New listing")
        val listings = app.listings
        val id = listingFolder().name.substringAfterLast('_')
        thread {
            listings.markUploaded(id, Instant.parse("2026-12-27T10:00:00Z"))
            listings.removeFromPhone(id) { _, into -> into.writeBytes(byteArrayOf(1)) }
        }.join()

        waitFor("Quartz necklace").performClick()
        waitFor("On the share. Only thumbnails are on this phone.")
        waitForDescription("Video 1").performScrollTo().performClick()

        compose.onNodeWithText("Photos and video · 1").assertExists()
        assertEquals(emptyList<FakePlayer>(), players)
    }
}
