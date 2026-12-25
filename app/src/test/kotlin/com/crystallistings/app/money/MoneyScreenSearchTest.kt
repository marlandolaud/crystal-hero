package com.crystallistings.app.money

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The search box over Money's Bulk purchases list. */
@RunWith(AndroidJUnit4::class)
class MoneyScreenSearchTest {

    @get:Rule
    val compose = createComposeRule()

    private fun purchase(title: String, supplier: String = "Alibaba", notes: String = "", madeFrom: List<String> = emptyList()) =
        PurchaseSummary(
            id = title.lowercase().replace(' ', '-'),
            title = title,
            meta = "$supplier · Nov 28 · $8.00 each · 30 left",
            total = "$240.00",
            madeFrom = madeFrom,
            notes = notes,
            supplier = supplier,
        )

    private val quartz = purchase("Quartz points", supplier = "eBay", notes = "Order 1234 from the Brazil seller")
    private val amethyst = purchase("Amethyst clusters", madeFrom = listOf("Amethyst pendant"))
    private val citrine = purchase("Citrine tumbles", supplier = "Other")

    /** Shows Money with [purchases], its search held here as the app holds it, starting at [search]. */
    private fun show(vararg purchases: PurchaseSummary, search: String = "") {
        compose.setContent {
            var text by remember { mutableStateOf(search) }
            MoneyScreen(purchases.toList(), onBack = {}, onAddPurchase = {}, search = text, onSearch = { text = it })
        }
    }

    private val searchBox get() = compose.onNodeWithContentDescription("Search purchases")

    private fun shown(vararg titles: String) {
        listOf(quartz, amethyst, citrine).forEach { purchase ->
            compose.onAllNodesWithText(purchase.title).assertCountEquals(if (purchase.title in titles) 1 else 0)
        }
    }

    @Test
    fun theSearchBoxSaysWhatItSearches() {
        show(quartz, amethyst, citrine)

        compose.onNodeWithText("Search purchases").assertExists()
        shown("Quartz points", "Amethyst clusters", "Citrine tumbles")
    }

    @Test
    fun typingNarrowsTheListToThePurchasesThatMatch() {
        show(quartz, amethyst, citrine)

        searchBox.performTextInput("brazil")

        shown("Quartz points")
    }

    @Test
    fun aWordFromAListingMadeFromAPurchaseFindsIt() {
        show(quartz, amethyst, citrine)

        searchBox.performTextInput("pend")

        shown("Amethyst clusters")
    }

    @Test
    fun theClearButtonEmptiesTheSearchAndEveryPurchaseComesBack() {
        show(quartz, amethyst, citrine, search = "ebay")
        shown("Quartz points")

        compose.onNodeWithContentDescription("Clear search").performClick()

        shown("Quartz points", "Amethyst clusters", "Citrine tumbles")
        compose.onNode(hasSetTextAction() and hasText("ebay")).assertDoesNotExist()
    }

    @Test
    fun thereIsNoClearButtonWhileTheSearchIsEmpty() {
        show(quartz, amethyst)

        compose.onNodeWithContentDescription("Clear search").assertDoesNotExist()
    }

    @Test
    fun aSearchThatFindsNothingSaysWhatSheTypedInPlaceOfTheList() {
        show(quartz, amethyst, citrine)

        searchBox.performTextInput("moonstone")

        compose.onNodeWithText("No purchases match “moonstone”").assertExists()
        shown()
    }

    @Test
    fun aBlankSearchShowsEveryPurchase() {
        show(quartz, amethyst, citrine, search = "   ")

        shown("Quartz points", "Amethyst clusters", "Citrine tumbles")
    }

    @Test
    fun withNoPurchasesThereIsNoSearchBoxJustTheNoPurchasesMessage() {
        show()

        searchBox.assertDoesNotExist()
        compose.onNodeWithText("No purchases yet. Log a bulk purchase to see what each piece cost.").assertExists()
    }

    @Test
    fun whatSheTypesGoesToOnSearch() {
        val typed = mutableListOf<String>()
        compose.setContent { MoneyScreen(listOf(quartz), onBack = {}, onAddPurchase = {}, onSearch = { typed += it }) }

        searchBox.performTextInput("rose")

        assertEquals(listOf("rose"), typed)
    }

    @Test
    fun theClearButtonSendsAnEmptySearch() {
        val typed = mutableListOf<String>()
        compose.setContent {
            MoneyScreen(listOf(quartz), onBack = {}, onAddPurchase = {}, search = "qua", onSearch = { typed += it })
        }

        compose.onNodeWithContentDescription("Clear search").performClick()

        assertEquals(listOf(""), typed)
    }
}
