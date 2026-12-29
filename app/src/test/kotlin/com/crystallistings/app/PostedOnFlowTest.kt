package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.Platform
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import com.crystallistings.domain.ShareRebuild
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.util.concurrent.Executors

/** Integration: saying where a listing is posted, and its circles on Listings, through the real app, folders and index. */
@RunWith(AndroidJUnit4::class)
class PostedOnFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** Closes the app, so it doesn't stay open into the tests that follow and keep them from going idle. */
    @After
    fun close() {
        scenario?.close()
    }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        val shown = hasText(text) and !isSelectable()
        compose.waitUntil(5_000) { compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodes(shown)[0]
    }

    private fun listing(title: String = "Quartz necklace", vararg postedOn: Platform, then: (id: String) -> Unit = {}): String =
        onWorkerThread {
            val id = (app.listings.create(ListingForm(title, price = "24")) as SaveResult.Saved).listing.id
            postedOn.forEach { app.listings.setPosted(id, it, true) }
            then(id)
            id
        }

    private fun open(title: String = "Quartz necklace") {
        waitFor(title).performClick()
        waitFor("Posted on")
    }

    private fun button(name: String) = compose.onNode(hasText(name) and isSelectable())

    private fun saved(id: String): Listing = checkNotNull(app.listings.get(id))

    private fun waitUntilSaved(id: String, vararg platforms: Platform) =
        compose.waitUntil(5_000) { saved(id).postedOn == platforms.toList() }

    private fun waitForCircles(said: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasContentDescription(said), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun circles() =
        compose.onAllNodes(hasContentDescription("Posted on", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun aTapSavesAtOnceWithoutSaveAndListingsShowsIt() {
        val id = listing()
        launch()
        open()

        button("Mercari").assertIsNotSelected().performScrollTo().performClick()
        button("Depop").performClick()

        button("Mercari").assertIsSelected()
        button("Depop").assertIsSelected()
        button("Facebook").assertIsNotSelected()
        waitUntilSaved(id, Platform.Depop, Platform.Mercari)
        compose.onNodeWithContentDescription("Back").performClick()
        waitForCircles("Posted on Depop and Mercari")

        open()
        button("Depop").assertIsSelected().performClick()
        button("Depop").assertIsNotSelected()
        waitUntilSaved(id, Platform.Mercari)
        compose.onNodeWithContentDescription("Back").performClick()
        waitForCircles("Posted on Mercari")
    }

    @Test
    fun aTapJustBeforeSheLeavesIsStillSaved() {
        val id = listing()
        launch()
        open()

        button("Depop").performClick()
        compose.onNodeWithContentDescription("Back").performClick()

        waitUntilSaved(id, Platform.Depop)
        waitForCircles("Posted on Depop")
    }

    @Test
    fun whatSheTypedStaysTypedAndUnsaved() {
        val id = listing()
        launch()
        open()
        compose.onNode(hasText("Description") and hasSetTextAction()).performTextInput("Clear quartz")

        button("Facebook").performClick()
        waitUntilSaved(id, Platform.FacebookMarketplace)

        compose.onNode(hasText("Description") and hasSetTextAction()).assertTextContains("Clear quartz")
        assertEquals("", saved(id).description)
        compose.onNodeWithText("Save").performClick()
        waitForCircles("Posted on Facebook Marketplace")
        assertEquals("Clear quartz", saved(id).description)
        assertEquals(listOf(Platform.FacebookMarketplace), saved(id).postedOn)
    }

    @Test
    fun aTapThatCantBeSavedGoesBackAndSaysSo() {
        val id = listing(postedOn = arrayOf(Platform.Depop))
        launch()
        open()
        // Something in the way of the file each save is written to first, so none can be.
        val folder = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!
        File(folder, "listing.json.tmp").mkdirs()

        button("Mercari").performClick()

        waitFor("Couldn't save where it's posted. Try again.").assertIsDisplayed()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Mercari") and isSelected()).fetchSemanticsNodes().isEmpty() }
        button("Depop").assertIsSelected()
        assertEquals(listOf(Platform.Depop), saved(id).postedOn)

        File(folder, "listing.json.tmp").delete()
        button("Mercari").performClick()
        waitUntilSaved(id, Platform.Depop, Platform.Mercari)
        button("Mercari").assertIsSelected()
    }

    @Test
    fun aNewListingHasNoRowUntilItIsSaved() {
        launch()
        waitFor("New listing").performClick()
        waitFor("From bulk purchase")

        compose.onNodeWithText("Posted on").assertDoesNotExist()
        button("Depop").assertDoesNotExist()
    }

    @Test
    fun aSoldListingOnTheShareStaysSoAndKeepsItsCircles() {
        val id = listing(postedOn = arrayOf(Platform.Depop)) {
            app.listings.markUploaded(it, Instant.parse("2026-12-28T12:00:00Z"))
            app.listings.markSold(it, SaleForm(date = "2026-12-20", price = "24"))
        }
        launch()
        waitForCircles("Posted on Depop")
        open()

        button("Mercari").performClick()
        waitUntilSaved(id, Platform.Depop, Platform.Mercari)

        assertEquals(ListingStatus.Uploaded, saved(id).status)
        assertEquals("2026-12-20", saved(id).sale?.date.toString())
        compose.onNodeWithContentDescription("Back").performClick()
        waitForCircles("Posted on Depop and Mercari")
    }

    @Test
    fun markAsSoldStartsOnTheOnePlatformItIsPostedOn() {
        listing(postedOn = arrayOf(Platform.Mercari))
        launch()
        open()

        waitFor("Mark as sold").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Sale price") and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

        compose.onNode(hasText("Mercari") and isSelected()).assertExists()
        compose.onNodeWithText("Save").performClick()
        waitFor("Posted on")
        compose.onNodeWithText("on Mercari", substring = true).assertExists()
    }

    @Test
    fun theCirclesSurviveARestartAndALostIndex() {
        listing(postedOn = arrayOf(Platform.FacebookMarketplace, Platform.Mercari))
        launch()
        waitForCircles("Posted on Facebook Marketplace and Mercari")
        scenario?.close()
        launch()
        waitForCircles("Posted on Facebook Marketplace and Mercari")
        scenario?.close()
        // The app's database lost: the folders say where each listing is posted.
        onWorkerThread { app.listings.rebuildIndex() }

        launch()

        waitForCircles("Posted on Facebook Marketplace and Mercari")
        assertEquals(1, circles())
    }

    @Test
    fun aListingRestoredFromTheShareKeepsWhereItIsPosted() {
        val remote = FakeRemoteFiles()
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        remote.files["2026/2026-12-18_amethyst-cluster_e5f6/listing.json"] =
            """
            {"id": "e5f6", "title": "Amethyst cluster", "description": "", "price": 35,
             "createdAt": "2026-12-18T17:00:00Z", "photos": [], "status": "uploaded",
             "uploadedAt": "2026-12-19T10:00:00Z", "postedOn": ["facebook", "depop"]}
            """.trimIndent().encodeToByteArray()
        onWorkerThread { ShareRebuild(app.listings).rebuild(remote, thumbnail = { _, _ -> }) }

        launch()

        waitForCircles("Posted on Facebook Marketplace and Depop")
        open("Amethyst cluster")
        button("Facebook").assertIsSelected()
        button("Depop").assertIsSelected()
        button("Mercari").assertIsNotSelected()
    }
}
