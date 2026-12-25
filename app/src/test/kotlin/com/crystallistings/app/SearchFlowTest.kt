package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Integration: search and the status chips through the real activity, view model, folders and Room index. */
@RunWith(AndroidJUnit4::class)
class SearchFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val filesDir = ApplicationProvider.getApplicationContext<Context>().filesDir

    private fun listing(id: String, title: String, description: String, day: Int, status: String, sale: String? = null) {
        val slug = title.lowercase().replace(' ', '-')
        val folder = File(filesDir, "Crystals/2026/2026-12-${"%02d".format(day)}_${slug}_$id").apply { mkdirs() }
        File(folder, "listing.json").writeText(
            """
            {"id": "$id", "title": "$title", "description": "$description", "price": null,
             "createdAt": "2026-12-${"%02d".format(day)}T12:00:00Z", "photos": [], "status": "$status"${sale?.let { ", \"sale\": $it" }.orEmpty()}}
            """.trimIndent(),
        )
    }

    private fun shown(title: String) = compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty()

    private fun waitUntilShown(vararg titles: String) = compose.waitUntil(5_000) { titles.all(::shown) }

    private fun waitUntilGone(vararg titles: String) = compose.waitUntil(5_000) { titles.none(::shown) }

    private fun searchBar() = compose.onNode(hasSetTextAction())

    private fun chip(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun withThreeListings(test: () -> Unit) {
        listing("a1b2", "Quartz necklace", "Clear point on a chain", day = 20, status = "draft")
        listing("c3d4", "Citrine point", "Golden", day = 11, status = "uploaded")
        listing("e5f6", "Silver pendant", "Rose quartz heart", day = 5, status = "uploaded")
        ActivityScenario.launch(MainActivity::class.java).use {
            waitUntilShown("Quartz necklace", "Citrine point", "Silver pendant")
            test()
        }
    }

    @Test
    fun typingQuartzFindsEveryListingWithThatWord() = withThreeListings {
        searchBar().performTextInput("QUARTZ")

        waitUntilGone("Citrine point")
        compose.onNodeWithText("Quartz necklace").assertIsDisplayed()
        compose.onNodeWithText("Silver pendant").assertIsDisplayed()
    }

    @Test
    fun aChipNarrowsTheSearchAndAllWidensItAgain() = withThreeListings {
        searchBar().performTextInput("quartz")
        chip("On share").performClick()

        waitUntilGone("Quartz necklace", "Citrine point")
        compose.onNodeWithText("Silver pendant").assertIsDisplayed()

        chip("All").performClick()
        waitUntilShown("Quartz necklace", "Silver pendant")
    }

    @Test
    fun aSearchThatFindsNothingSaysSoAndClearingItShowsEverythingAgain() = withThreeListings {
        searchBar().performTextInput("obsidian")

        waitUntilShown("No listings match “obsidian”")
        waitUntilGone("Quartz necklace", "Citrine point", "Silver pendant")

        searchBar().performTextReplacement("")
        waitUntilShown("Quartz necklace", "Citrine point", "Silver pendant")
    }

    @Test
    fun onPhoneAndSoldTogetherShowTheDraftsAndTheSoldListings() {
        val sale = """{"date":"2026-12-19","platform":"depop","price":24.00,"shippingCharged":0,"fees":0,"shippingPaid":0}"""
        listing("a1b2", "Quartz necklace", "", day = 20, status = "draft")
        listing("c3d4", "Citrine point", "", day = 11, status = "uploaded")
        listing("e5f6", "Silver pendant", "", day = 5, status = "uploaded", sale = sale)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitUntilShown("Quartz necklace", "Citrine point", "Silver pendant")

            chip("On phone").performClick()
            chip("Sold").performClick()

            waitUntilGone("Citrine point")
            compose.onNodeWithText("Quartz necklace").assertIsDisplayed()
            compose.onNodeWithText("Silver pendant").assertIsDisplayed()
            chip("On phone").assertIsSelected()
            chip("Sold").assertIsSelected()
        }
    }
}
