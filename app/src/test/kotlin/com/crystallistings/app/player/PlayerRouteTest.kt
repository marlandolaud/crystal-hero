package com.crystallistings.app.player

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.CrystalApplication
import com.crystallistings.app.FakePlayer
import com.crystallistings.app.ListingsViewModel
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.Shot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.concurrent.thread
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** The player on its own, with the app's real listings and a fake player. */
@RunWith(AndroidJUnit4::class)
class PlayerRouteTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private var closed = 0

    private fun waitFor(matcher: SemanticsMatcher) =
        compose.waitUntil(5_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /** A listing holding one video, 01.mp4. Saved off the main thread, where Room refuses to run. */
    private fun listingWithVideo(): String {
        var id: Result<String>? = null
        val listings = app.listings
        thread {
            id = runCatching {
                val listing = (listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing
                listings.addVideo(listing.id, listings.newCapture(listing.id, Shot.Video).apply { writeBytes(byteArrayOf(1, 2, 3)) })
                listing.id
            }
        }.join()
        return id!!.getOrThrow()
    }

    private fun video() = File(app.filesDir, "Crystals").walk().single { it.name == "01.mp4" }

    private fun show(player: FakePlayer, id: String = listingWithVideo(), modifier: Modifier = Modifier): FakePlayer {
        val viewModel = ListingsViewModel(app.listings)
        compose.setContent { Box(modifier) { PlayerRoute(viewModel, id, "01.mp4", player, onClose = { closed++ }) } }
        return player
    }

    /** The player showing the video, already playing. */
    private fun playing(player: FakePlayer = FakePlayer(), modifier: Modifier = Modifier): FakePlayer {
        show(player, modifier = modifier)
        waitFor(hasContentDescription("Pause"))
        return player
    }

    private fun seekTo(millis: Float) =
        compose.onNodeWithContentDescription("Position").performSemanticsAction(SemanticsActions.SetProgress) { it(millis) }

    @Test
    fun theVideoPlaysRightAwayWithItsTimes() {
        val player = playing()

        assertEquals(video(), player.file)
        assertTrue(player.playing)
        compose.onNodeWithText("0:00").assertIsDisplayed()
        compose.onNodeWithText("0:24").assertIsDisplayed()
    }

    @Test
    fun theElapsedTimeFollowsTheVideo() {
        val player = playing()

        compose.runOnUiThread { player.runTo(5_300) }

        waitFor(hasText("0:05"))
        assertEquals(
            "0:05 of 0:24",
            compose.onNodeWithContentDescription("Position").fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
    }

    @Test
    fun pauseStopsItWhereItIsAndPlayGoesOnFromThere() {
        val player = playing()
        compose.runOnUiThread { player.runTo(5_300) }

        compose.onNodeWithContentDescription("Pause").performClick()
        assertEquals(false, player.playing)
        waitFor(hasText("0:05"))
        compose.onNodeWithContentDescription("Play").performClick()

        assertEquals(true, player.playing)
        assertEquals(5_300L, player.position)
    }

    @Test
    fun theSeekBarMovesItWhilePlaying() {
        val player = playing()

        seekTo(12_000f)

        assertEquals(12_000L, player.position)
        assertEquals(true, player.playing)
        waitFor(hasText("0:12"))
    }

    @Test
    fun theSeekBarMovesItWhilePausedAndItStaysPaused() {
        val player = playing()
        compose.onNodeWithContentDescription("Pause").performClick()

        seekTo(12_000f)

        assertEquals(12_000L, player.position)
        assertEquals(false, player.playing)
        waitFor(hasText("0:12"))
    }

    @Test
    fun itStopsAtTheEndAndPlayStartsItAgainFromTheBeginning() {
        val player = playing(FakePlayer(length = 24_700))
        compose.runOnUiThread { player.runTo(24_700) }

        waitFor(hasContentDescription("Play"))
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("0:25")).fetchSemanticsNodes().size == 2 }
        compose.onNodeWithContentDescription("Play").performClick()

        assertEquals(0L, player.position)
        assertEquals(true, player.playing)
        waitFor(hasText("0:00"))
    }

    /** Checks the picture of a video [ratio] wide for each unit of height is all on a [width] by [height] screen. */
    private fun assertWhole(ratio: Float, width: Int, height: Int) {
        playing(FakePlayer(shape = ratio), Modifier.size(width.dp, height.dp))

        val screen = compose.onNodeWithContentDescription("Video").fetchSemanticsNode().boundsInRoot
        val picture = compose.onNodeWithTag("picture").fetchSemanticsNode()
        assertEquals(ratio, picture.size.width.toFloat() / picture.size.height, 0.02f)
        assertTrue("${picture.size} in $screen", picture.size.width <= screen.width && picture.size.height <= screen.height)
        // As big as fits: it reaches the sides, or the top and bottom.
        assertTrue(
            "${picture.size} in $screen",
            screen.width - picture.size.width < 2 || screen.height - picture.size.height < 2,
        )
    }

    @Test
    fun aTallVideoIsShownWholeOnATallScreen() = assertWhole(9f / 16f, width = 300, height = 450)

    @Test
    fun aWideVideoIsShownWholeOnATallScreen() = assertWhole(16f / 9f, width = 300, height = 450)

    @Test
    fun aTallVideoIsShownWholeOnAWideScreen() = assertWhole(9f / 16f, width = 310, height = 220)

    @Test
    fun aVideoThatCantBePlayedSaysSoWithAWayBack() {
        val player = playing()

        compose.runOnUiThread { player.fail() }

        waitFor(hasText("Couldn't play this video"))
        compose.onNodeWithContentDescription("Play").assertDoesNotExist()
        compose.onNodeWithContentDescription("Position").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close video").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun aVideoGoneFromThePhoneSaysSoWithAWayBack() {
        val id = listingWithVideo()
        video().delete()

        val player = show(FakePlayer(), id)

        waitFor(hasText("Couldn't play this video"))
        assertEquals(null, player.file)
        compose.onNodeWithContentDescription("Close video").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun aListingNoLongerOnThePhoneSaysSoToo() {
        show(FakePlayer(), id = "zzzz")

        waitFor(hasText("Couldn't play this video"))
    }

    @Test
    fun playingLeavesTheFileAsItWas() {
        val player = playing()
        compose.runOnUiThread { player.runTo(24_000) }
        waitFor(hasContentDescription("Play"))

        assertEquals(listOf<Byte>(1, 2, 3), video().readBytes().toList())
    }

    /** Whether anything on screen is keeping the phone awake. */
    private fun keepsScreenOn(view: View = compose.activity.window.decorView): Boolean =
        view.keepScreenOn || (view is ViewGroup && (0 until view.childCount).any { keepsScreenOn(view.getChildAt(it)) })

    @Test
    fun theScreenStaysOnWhileItPlaysSoALongVideoIsntCutShort() {
        playing()
        assertEquals(true, keepsScreenOn())

        compose.onNodeWithContentDescription("Pause").performClick()
        compose.waitForIdle()

        assertEquals(false, keepsScreenOn())
    }

    /** Holds back the listings' file work until [letGo], as a slow phone would. */
    private class SlowFiles : CoroutineDispatcher() {
        private val waiting = mutableListOf<Runnable>()
        private var held = true

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (held) waiting += block else Dispatchers.IO.dispatch(context, block)
        }

        fun letGo() {
            held = false
            waiting.forEach { Dispatchers.IO.dispatch(EmptyCoroutineContext, it) }
        }
    }

    @Test
    fun leavingTheAppBeforeTheVideoHasLoadedLeavesItPaused() {
        val files = SlowFiles()
        val viewModel = ListingsViewModel(app.listings, io = files)
        val id = listingWithVideo()
        val player = FakePlayer()
        compose.setContent { PlayerRoute(viewModel, id, "01.mp4", player, onClose = {}) }
        compose.waitForIdle()

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        files.letGo()

        compose.waitUntil(5_000) {
            // Looking at the screen lets the main thread get on with opening it.
            compose.onAllNodes(hasContentDescription("Play")).fetchSemanticsNodes()
            player.file != null
        }
        assertEquals(false, player.playing)
    }
}
