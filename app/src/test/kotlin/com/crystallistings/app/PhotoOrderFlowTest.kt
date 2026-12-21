package com.crystallistings.app

import android.Manifest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import androidx.room.Room
import com.crystallistings.app.listing.ListingDatabase
import com.crystallistings.app.listing.RoomListingIndex
import com.crystallistings.domain.Listings
import java.io.File
import java.time.Clock
import kotlin.concurrent.thread

/** Integration: reordering and deleting a listing's photos through the real app, folders and index. */
@RunWith(AndroidJUnit4::class)
class PhotoOrderFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    @Before
    fun useFakeCamera() {
        app.cameraFactory = { FakeCamera() }
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text, substring)
    }

    /** The editor opens on each photo taken: keep it as it is, back to the camera. */
    private fun keepAsIs() {
        waitFor("Keep as is").performClick()
    }

    private fun waitForDescription(description: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithContentDescription(description)
    }

    private fun listingFolder() = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!

    /** The photos in listing.json, in its order. */
    private fun listedPhotos(): List<String> {
        val photos = JSONObject(File(listingFolder(), "listing.json").readText()).getJSONArray("photos")
        return List(photos.length()) { photos.getString(it) }
    }

    /** Waits until listing.json lists [photos], in that order. */
    private fun waitForListed(vararg photos: String) {
        compose.waitUntil(5_000) { listedPhotos() == photos.toList() }
    }

    /** A new listing, Quartz necklace, with three photos, open on its listing screen. */
    private fun quartzWithThreePhotos() {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        for (count in listOf("1 photo", "2 photos", "3 photos")) {
            waitForDescription("Take photo").performClick()
            keepAsIs()
            waitFor("Saving to this listing · $count")
        }
        compose.onNodeWithText("Done").performClick()
        waitForDescription("Photo 3")
    }

    private fun SemanticsNodeInteraction.performAction(label: String) {
        val actions = fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        compose.runOnUiThread { actions.single { it.label == label }.action() }
    }

    /**
     * Waits until Listings' cover is [name] in the listing folder, read from the index as that screen does
     * (off the main thread, as Room needs). The index is written just after listing.json.
     */
    private fun waitForCover(name: String) {
        val listings = app.listings
        val expected = File(listingFolder(), name)
        var cover: File? = null
        compose.waitUntil(5_000) {
            thread { cover = listings.summaries().single().cover }.join()
            cover == expected
        }
        assertEquals(expected, cover)
    }

    @Test
    fun movingAPhotoSavesTheNewOrderAndTheCoverFollowsIt() {
        quartzWithThreePhotos()

        compose.onNodeWithContentDescription("Photo 1").performAction("Move later")

        waitForListed("02.jpg", "01.jpg", "03.jpg")
        waitForCover("02.jpg")
        assertEquals(listOf("01.jpg", "02.jpg", "03.jpg", "listing.json"), listingFolder().list()!!.sorted())
    }

    @Test
    fun theNewOrderIsWhatTheListingOpensWithNextTime() {
        quartzWithThreePhotos()
        compose.onNodeWithContentDescription("Photo 3").performAction("Move earlier")
        waitForListed("01.jpg", "03.jpg", "02.jpg")

        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Quartz necklace").performClick()
        waitForDescription("Photo 3")

        assertEquals(listOf("01.jpg", "03.jpg", "02.jpg"), listedPhotos())
        compose.onNodeWithContentDescription("Photo 3").performAction("Move earlier")
        waitForListed("01.jpg", "02.jpg", "03.jpg")
    }

    @Test
    fun draggingAPhotoToTheFrontMakesItTheCover() {
        quartzWithThreePhotos()
        val tile = compose.onNodeWithContentDescription("Photo 1").fetchSemanticsNode().size

        compose.onNodeWithContentDescription("Photo 3").performScrollTo().performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(-tile.width * 0.25f, 0f)) }
            up()
        }

        waitForListed("03.jpg", "01.jpg", "02.jpg")
        waitForCover("03.jpg")
    }

    @Test
    fun deletingAPhotoAfterConfirmingRemovesItsFileAndItsEntry() {
        quartzWithThreePhotos()

        compose.onNodeWithContentDescription("Delete photo 2").performScrollTo().performClick()
        waitFor("Delete photo 2?")
        compose.onNodeWithText("Delete").performClick()

        // Shown once the delete is done: off listing.json first, then out of the folder.
        waitFor("Photos and video · 2").assertIsDisplayed()
        assertEquals(listOf("01.jpg", "03.jpg"), listedPhotos())
        assertEquals(listOf("01.jpg", "03.jpg", "listing.json"), listingFolder().list()!!.sorted())
        compose.onNodeWithContentDescription("Photo 3").assertDoesNotExist()

        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("2 photos", substring = true).assertIsDisplayed()
    }

    @Test
    fun deletingTheCoverMakesTheNextPhotoTheCover() {
        quartzWithThreePhotos()

        compose.onNodeWithContentDescription("Photo 1").performAction("Delete")
        waitFor("Delete photo 1?")
        compose.onNodeWithText("Delete").performClick()

        waitForListed("02.jpg", "03.jpg")
        waitForCover("02.jpg")
    }

    @Test
    fun aPhotoThatCouldntBeDeletedStaysOnTheListing() {
        quartzWithThreePhotos()
        // listing.json can't be rewritten: its temp file's name is taken by a folder.
        File(listingFolder(), "listing.json.tmp").mkdir()

        compose.onNodeWithContentDescription("Delete photo 2").performScrollTo().performClick()
        waitFor("Delete").performClick()

        waitFor("Couldn't delete that photo. Try again.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo 3").assertIsDisplayed()
        assertEquals(listOf("01.jpg", "02.jpg", "03.jpg"), listedPhotos())
        assertEquals(true, File(listingFolder(), "02.jpg").isFile)
    }

    @Test
    fun aMoveThatCouldntBeSavedPutsTheGridBack() {
        quartzWithThreePhotos()
        File(listingFolder(), "listing.json.tmp").mkdir()

        compose.onNodeWithContentDescription("Photo 1").performAction("Move later")

        waitFor("Couldn't move that photo. Try again.").assertIsDisplayed()
        assertEquals(listOf("01.jpg", "02.jpg", "03.jpg"), listedPhotos())
        // Back in the order on the phone: the first tile is still 01.jpg, so moving it later works once it can.
        File(listingFolder(), "listing.json.tmp").delete()
        compose.onNodeWithContentDescription("Photo 1").performAction("Move later")
        waitForListed("02.jpg", "01.jpg", "03.jpg")
    }

    @Test
    fun movesMadeOneAfterAnotherAllCount() {
        quartzWithThreePhotos()

        compose.onNodeWithContentDescription("Photo 1").performAction("Move later")
        compose.onNodeWithContentDescription("Photo 3").performAction("Move earlier")
        compose.onNodeWithContentDescription("Photo 1").performAction("Move later")

        waitForListed("03.jpg", "02.jpg", "01.jpg")
        compose.waitForIdle()
        assertEquals(listOf("03.jpg", "02.jpg", "01.jpg"), listedPhotos())
    }

    @Test
    fun theOrderIsReadBackFromThePhoneAfterARestart() {
        quartzWithThreePhotos()
        compose.onNodeWithContentDescription("Photo 3").performAction("Move earlier")
        waitForListed("01.jpg", "03.jpg", "02.jpg")

        // A restart that lost the app's database too: a new index, rebuilt from the listing folders.
        val root = File(app.filesDir, "Crystals")
        val db = Room.inMemoryDatabaseBuilder(app, ListingDatabase::class.java).allowMainThreadQueries().build()
        val restarted = Listings(root, RoomListingIndex(db.listings()), Clock.systemDefaultZone())
        restarted.rebuildIndex()

        val listing = restarted.summaries().single()
        assertEquals(listOf("01.jpg", "03.jpg", "02.jpg"), restarted.get(listing.id)!!.photos)
        assertEquals(File(listingFolder(), "01.jpg"), listing.cover)
        db.close()
    }
}
