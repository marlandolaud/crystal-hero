package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device: logging a bulk purchase on the Money screen, kept in app-private storage. */
@RunWith(AndroidJUnit4::class)
class MoneyDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val purchases = File(context.filesDir, "Purchases")

    /** Each test starts and ends with no purchases: app data survives reinstalls, so earlier runs could leave some. */
    @Before
    @After
    fun forgetPurchases() {
        purchases.deleteRecursively()
    }

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun type(label: String, text: String) =
        compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo().performClick().performTextInput(text)

    @Test
    fun aPurchaseLoggedShowsItsTotalAndCostPerPieceOnMoney() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("No purchases yet")
        compose.onNodeWithText("Add purchase").performClick()
        waitFor("Item cost")

        type("Name", "Amethyst clusters")
        type("Item cost", "60")
        type("Shipping", "12.50")
        type("Sales tax", "5")
        type("Pieces", "5")
        compose.onNodeWithText("eBay").performScrollTo().performClick()
        waitFor("Total $77.50 · $15.50 each")
        compose.onNodeWithText("Save").performClick()

        waitFor("Amethyst clusters, 5 pcs")
        compose.onNodeWithText("$15.50 each · 5 left", substring = true).assertIsDisplayed()
        compose.onNodeWithText("$77.50").assertIsDisplayed()
        assertTrue(File(purchases.listFiles()!!.single(), "purchase.json").isFile)
    }
}
