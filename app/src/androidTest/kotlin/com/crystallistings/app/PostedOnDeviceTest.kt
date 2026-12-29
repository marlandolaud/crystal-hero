package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device or emulator: saying where a listing is posted, and its circles on Listings. */
@RunWith(AndroidJUnit4::class)
class PostedOnDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()

    /** Starts with one listing with a long title, and ends with none, so other device tests see a clean app. */
    private val oneListing = object : ExternalResource() {
        override fun before() {
            clear()
            app.listings.create(ListingForm(TITLE, price = "24"))
        }

        override fun after() = clear()

        private fun clear() {
            File(app.filesDir, "Crystals").deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(oneListing).around(compose)

    private fun open() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(TITLE)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(TITLE).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Posted on")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun button(name: String) = compose.onNode(hasText(name) and isSelectable()).performScrollTo()

    private fun backToCircles(said: String) {
        compose.onNodeWithContentDescription("Back").performScrollTo().performClick()
        val circles = hasContentDescription(said)
        compose.waitUntil(5_000) { compose.onAllNodes(circles, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(circles, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun eachTapShowsOnTheListingAndOnItsCard() {
        open()
        button("Facebook").performClick()
        button("Depop").performClick()
        button("Mercari").performClick()
        backToCircles("Posted on Facebook Marketplace, Depop and Mercari")

        open()
        button("Facebook").assertIsSelected().performClick()
        button("Facebook").assertIsNotSelected()
        button("Depop").assertIsSelected()
        backToCircles("Posted on Depop and Mercari")
    }

    private companion object {
        const val TITLE = "Raw amethyst cluster from Uruguay with calcite, deep purple"
    }
}
