package com.crystallistings.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a device or emulator: real touch reorders the grid, and a confirmed delete removes the file. */
@RunWith(AndroidJUnit4::class)
class PhotoOrderDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")
    private lateinit var id: String

    /** Quartz necklace with three photos, made before the app opens; and no listings left after. */
    private val quartz = object : ExternalResource() {
        override fun before() {
            clear()
            id = (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id
            repeat(3) {
                val capture = app.listings.newCapture(id).apply { writeBytes(byteArrayOf(-1, -40, -1, -39)) }
                app.listings.addPhoto(id, capture)
            }
        }

        override fun after() = clear()

        private fun clear() {
            crystals.deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(quartz).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun folder() = crystals.walk().single { it.name == "listing.json" }.parentFile!!

    private fun listedPhotos(): List<String> {
        val photos = JSONObject(File(folder(), "listing.json").readText()).getJSONArray("photos")
        return List(photos.length()) { photos.getString(it) }
    }

    private fun waitForListed(vararg photos: String) {
        compose.waitUntil(10_000) { listedPhotos() == photos.toList() }
    }

    private fun openQuartz() {
        waitFor(hasText("Quartz necklace"))
        compose.onNodeWithText("Quartz necklace").performClick()
        waitFor(hasContentDescription("Photo 3"))
    }

    @Test
    fun holdingAndDraggingThePhotoToTheFrontMakesItFirst() {
        openQuartz()
        val tile = compose.onNodeWithContentDescription("Photo 1").fetchSemanticsNode().size

        compose.onNodeWithContentDescription("Photo 3").performScrollTo().performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            repeat(20) { moveBy(Offset(-tile.width * 0.12f, 0f)) }
            up()
        }

        waitForListed("03.jpg", "01.jpg", "02.jpg")
        assertEquals(File(folder(), "03.jpg"), app.listings.summaries().single().cover)
    }

    @Test
    fun talkBackActionsMoveAPhoto() {
        openQuartz()
        val actions = compose.onNodeWithContentDescription("Photo 1").fetchSemanticsNode()
            .config.getOrNull(SemanticsActions.CustomActions).orEmpty()

        compose.runOnUiThread { actions.single { it.label == "Move later" }.action() }

        waitForListed("02.jpg", "01.jpg", "03.jpg")
    }

    @Test
    fun deletingAPhotoAsksThenRemovesTheFile() {
        openQuartz()

        compose.onNodeWithContentDescription("Delete photo 2").performScrollTo().performClick()
        waitFor(hasText("Delete photo 2?"))
        compose.onNodeWithText("Delete").performClick()

        waitFor(hasText("Photos and video · 2"))
        assertEquals(listOf("01.jpg", "03.jpg"), listedPhotos())
        assertEquals(listOf("01.jpg", "03.jpg", "listing.json"), folder().list()!!.sorted())
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor(hasText("2 photos", substring = true))
        compose.onNodeWithText("2 photos", substring = true).assertIsDisplayed()
    }
}
