package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device or emulator: create a listing and see it on the Listings screen. */
@RunWith(AndroidJUnit4::class)
class CreateListingDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val crystals = File(app.filesDir, "Crystals")

    /** Starts and ends with no listings on the phone, so other device tests see a clean app. */
    private val noListings = object : ExternalResource() {
        override fun before() = clear()
        override fun after() = clear()
        private fun clear() {
            crystals.deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(noListings).around(compose)

    @Test
    fun aNewListingAppearsOnListingsOnPhone() {
        compose.onNodeWithText("New listing").performClick()
        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Price").performTextInput("24.50")
        compose.onNodeWithText("Save").performClick()

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Quartz necklace").assertIsDisplayed()
        compose.onNode(hasText("On phone") and !isSelectable()).assertIsDisplayed()
        compose.onNodeWithText("0 photos", substring = true).assertIsDisplayed()
        assertTrue(crystals.walk().any { it.name == "listing.json" })
    }
}
