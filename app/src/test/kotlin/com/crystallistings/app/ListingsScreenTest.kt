package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingSummary
import com.crystallistings.domain.ListingsView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun emptyStateInvitesTheFirstListing() {
        compose.setContent { ListingsScreen(ListingsView.Empty, onNewListing = {}) }

        compose.onNodeWithText("No listings yet").assertIsDisplayed()
        compose.onNodeWithText("Tap New listing to start one.").assertIsDisplayed()
    }

    @Test
    fun showsEachListingTitle() {
        val view = ListingsView.Showing(
            listOf(ListingSummary("Quartz necklace"), ListingSummary("Citrine point")),
        )
        compose.setContent { ListingsScreen(view, onNewListing = {}) }

        compose.onNodeWithText("Quartz necklace").assertIsDisplayed()
        compose.onNodeWithText("Citrine point").assertIsDisplayed()
        compose.onNodeWithText("No listings yet").assertDoesNotExist()
    }

    @Test
    fun newListingButtonReportsTheTap() {
        var taps = 0
        compose.setContent { ListingsScreen(ListingsView.Empty, onNewListing = { taps++ }) }

        compose.onNodeWithText("New listing").performClick()

        assertEquals(1, taps)
    }

    @Test
    fun eachListingShowsItsDatePhotoCountAndStatus() {
        val view = ListingsView.Showing(
            listOf(ListingSummary("Quartz necklace", id = "a1b2", meta = "Dec 20 · 0 photos", status = "On phone")),
        )
        compose.setContent { ListingsScreen(view, onNewListing = {}) }

        compose.onNodeWithText("Dec 20 · 0 photos").assertIsDisplayed()
        compose.onNodeWithText("On phone").assertIsDisplayed()
    }

    @Test
    fun tappingAListingOpensIt() {
        val opened = mutableListOf<String>()
        val view = ListingsView.Showing(
            listOf(ListingSummary("Quartz necklace", id = "a1b2"), ListingSummary("Citrine point", id = "c3d4")),
        )
        compose.setContent { ListingsScreen(view, onNewListing = {}, onOpenListing = { opened += it }) }

        compose.onNodeWithText("Citrine point").performClick()

        assertEquals(listOf("c3d4"), opened)
    }
}
