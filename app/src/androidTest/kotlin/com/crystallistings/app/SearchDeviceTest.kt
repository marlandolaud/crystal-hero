package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device or emulator: search Listings and narrow them with the status chips. */
@RunWith(AndroidJUnit4::class)
class SearchDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")

    /** Starts with three listings on the phone and ends with none, so other device tests see a clean app. */
    private val threeListings = object : ExternalResource() {
        override fun before() {
            clear()
            listing("a1b2", "Quartz necklace", "Clear point on a chain", day = 20, status = "draft")
            listing("c3d4", "Citrine point", "Golden", day = 11, status = "uploaded")
            listing("e5f6", "Silver pendant", "Rose quartz heart", day = 5, status = "uploaded")
            app.listings.rebuildIndex()
        }

        override fun after() = clear()

        private fun clear() {
            crystals.deleteRecursively()
            app.listings.rebuildIndex()
        }

        private fun listing(id: String, title: String, description: String, day: Int, status: String) {
            val date = "2026-12-%02d".format(day)
            val folder = File(crystals, "2026/${date}_${title.lowercase().replace(' ', '-')}_$id").apply { mkdirs() }
            File(folder, "listing.json").writeText(
                """
                {"id": "$id", "title": "$title", "description": "$description", "price": null,
                 "createdAt": "${date}T12:00:00Z", "photos": [], "status": "$status"}
                """.trimIndent(),
            )
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(threeListings).around(compose)

    private fun shown(title: String) = compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun searchingAndChoosingAChipNarrowsListings() {
        compose.waitUntil(5_000) { shown("Citrine point") }

        compose.onNode(hasSetTextAction()).performTextInput("quartz")
        compose.waitUntil(5_000) { !shown("Citrine point") }
        compose.onNodeWithText("Quartz necklace").assertIsDisplayed()
        compose.onNodeWithText("Silver pendant").assertIsDisplayed()

        compose.onNode(hasText("On share") and isSelectable()).performClick()
        compose.waitUntil(5_000) { !shown("Quartz necklace") }
        compose.onNodeWithText("Silver pendant").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextInput(" obsidian")
        compose.waitUntil(5_000) { shown("No listings on the share match “quartz obsidian”") }
    }
}
