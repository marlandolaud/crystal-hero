package com.crystallistings.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingSummary
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.Search
import com.crystallistings.domain.StatusFilter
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
        compose.onNode(hasText("On phone") and !isSelectable()).assertIsDisplayed()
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

    private val showing = ListingsView.Showing(listOf(ListingSummary("Quartz necklace", id = "a1b2")))

    @Test
    fun typingInTheSearchBarReportsTheSearch() {
        val searches = mutableListOf<Search>()
        compose.setContent {
            var search by remember { mutableStateOf(Search(filter = StatusFilter.OnShare)) }
            ListingsScreen(showing, onNewListing = {}, search = search, onSearch = { search = it; searches += it })
        }

        compose.onNodeWithText("Search quartz, necklace, amethyst…").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("quartz")

        assertEquals(Search("quartz", StatusFilter.OnShare), searches.last())
    }

    @Test
    fun theSearchBarShowsTheSearchText() {
        compose.setContent { ListingsScreen(showing, onNewListing = {}, search = Search("rose")) }

        compose.onNode(hasSetTextAction()).assert(hasText("rose"))
    }

    @Test
    fun theChipsShowWhichIsChosenAndReportATap() {
        val searches = mutableListOf<Search>()
        compose.setContent {
            ListingsScreen(showing, onNewListing = {}, search = Search("rose", StatusFilter.OnPhone), onSearch = { searches += it })
        }

        compose.onNode(hasText("On phone") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("All") and isSelectable()).assertIsNotSelected()
        compose.onNode(hasText("On share") and isSelectable()).assertIsNotSelected().performClick()
        compose.onNode(hasText("All") and isSelectable()).performClick()

        assertEquals(listOf(Search("rose", setOf(StatusFilter.OnPhone, StatusFilter.OnShare)), Search("rose", StatusFilter.All)), searches)
    }

    @Test
    fun twoChipsShowAsPickedAtOnceAndATapTurnsOneOff() {
        val searches = mutableListOf<Search>()
        compose.setContent {
            val both = Search("rose", setOf(StatusFilter.OnPhone, StatusFilter.Sold))
            ListingsScreen(showing, onNewListing = {}, search = both, onSearch = { searches += it })
        }

        compose.onNode(hasText("On phone") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Sold") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("All") and isSelectable()).assertIsNotSelected()
        compose.onNode(hasText("On share") and isSelectable()).assertIsNotSelected()
        compose.onNode(hasText("Sold") and isSelectable()).performClick()

        assertEquals(listOf(Search("rose", StatusFilter.OnPhone)), searches)
    }

    @Test
    fun aSearchThatFindsNothingShowsItsMessageAndKeepsTheSearchBar() {
        compose.setContent {
            ListingsScreen(ListingsView.NoMatches("No listings match “zzz”"), onNewListing = {}, search = Search("zzz"))
        }

        compose.onNodeWithText("No listings match “zzz”").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNode(hasText("All") and isSelectable()).assertIsDisplayed()
        compose.onNodeWithText("No listings yet").assertDoesNotExist()
    }

    @Test
    fun withNoListingsYetThereIsNothingToSearch() {
        compose.setContent { ListingsScreen(ListingsView.Empty, onNewListing = {}) }

        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNode(hasText("On share") and isSelectable()).assertDoesNotExist()
    }
}
