package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Integration: the real activity, view model, folders and Room index, on the JVM. */
@RunWith(AndroidJUnit4::class)
class ListingFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val filesDir = ApplicationProvider.getApplicationContext<Context>().filesDir

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text)
    }

    /** Waits until the listing form has closed (its Save button is gone). */
    private fun waitForListings() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
    }

    private fun create(title: String, description: String = "", price: String = "") {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput(title)
        if (description.isNotEmpty()) compose.onNodeWithText("Description").performTextInput(description)
        if (price.isNotEmpty()) compose.onNodeWithText("Price").performTextInput(price)
        compose.onNodeWithText("Save").performClick()
        waitForListings()
    }

    private fun listingJsons() = File(filesDir, "Crystals").walk().filter { it.name == "listing.json" }.toList()

    @Test
    fun aNewListingIsSavedToItsOwnFolderAndShownOnPhone() {
        create("Quartz necklace", "Clear quartz point", "24.50")

        waitFor("Quartz necklace").assertIsDisplayed()
        compose.onNode(hasText("On phone") and !isSelectable()).assertIsDisplayed()
        compose.onNodeWithText("0 photos", substring = true).assertIsDisplayed()
        val json = listingJsons().single()
        val year = LocalDate.now().year.toString()
        assertEquals(year, json.parentFile!!.parentFile!!.name)
        assertTrue(json.parentFile!!.name, json.parentFile!!.name.contains("_quartz-necklace_"))
        assertTrue(json.readText().contains("\"description\": \"Clear quartz point\""))
    }

    @Test
    fun aListingCantBeSavedWithoutATitle() {
        waitFor("New listing").performClick()
        waitFor("Description").performTextInput("No title yet")
        compose.onNodeWithText("Save").performClick()

        waitFor("Add a title").assertIsDisplayed()
        assertEquals(emptyList<File>(), listingJsons())
    }

    @Test
    fun editingAListingUpdatesItsFileAndTheList() {
        create("Quartz necklace", price = "24")

        compose.onNodeWithText("Quartz necklace").performClick()
        waitFor("Quartz necklace").assertIsDisplayed()
        compose.onNodeWithText("Title").performTextReplacement("Rose quartz necklace")
        compose.onNodeWithText("Price").performTextReplacement("30")
        compose.onNodeWithText("Save").performClick()
        waitForListings()

        waitFor("Rose quartz necklace").assertIsDisplayed()
        compose.onNodeWithText("Quartz necklace").assertDoesNotExist()
        val json = listingJsons().single()
        assertTrue(json.parentFile!!.name.contains("_rose-quartz-necklace_"))
        assertTrue(json.readText(), json.readText().contains("\"price\": 30,"))
    }

    @Test
    fun backFromANewListingSavesNothing() {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput("Never saved")
        compose.onNodeWithContentDescription("Back").performClick()

        waitFor("No listings yet").assertIsDisplayed()
        assertEquals(emptyList<File>(), listingJsons())
    }

    @Test
    fun aDoubleTapOnSaveSavesOnce() {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Save").performClick()
        if (compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Save").performClick()
        }
        waitForListings()

        waitFor("Quartz necklace").assertIsDisplayed()
        compose.onNodeWithText("New listing").assertIsDisplayed()
        assertEquals(1, listingJsons().size)
    }
}
