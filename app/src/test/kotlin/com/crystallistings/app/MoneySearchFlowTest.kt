package com.crystallistings.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.Supplier
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Integration: searching Money's Bulk purchases through the real app, and the search staying while she is on Money. */
@RunWith(AndroidJUnit4::class)
class MoneySearchFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    private val thisYear = LocalDate.now().year

    private val quartz = PurchaseForm(
        name = "Quartz points",
        date = "$thisYear-01-10",
        supplier = Supplier.Ebay,
        itemCost = "200",
        pieces = "30",
        notes = "Order 1234 from the Brazil seller",
    )
    private val amethyst = quartz.copy(name = "Amethyst clusters", date = "$thisYear-01-12", supplier = Supplier.Alibaba, notes = "Uruguay")

    private val searchBox get() = compose.onNodeWithContentDescription("Search purchases")

    private fun log(form: PurchaseForm) = app.purchases.add(form)

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodes(hasText(text, substring = true))[0]
    }

    private fun waitForDescription(description: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty() }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun openMoney() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitForDescription("Search purchases")
    }

    private fun shows(title: String, times: Int = 1) = compose.onAllNodesWithText(title).assertCountEquals(times)

    private fun search(text: String) {
        searchBox.performTextInput(text)
        compose.waitForIdle()
    }

    @Test
    fun theSearchIsStillThereAfterOpeningAPurchaseAndComingBack() {
        log(quartz)
        log(amethyst)
        openMoney()
        search("brazil")

        waitFor("Quartz points").performClick()
        waitFor("Edit purchase")
        compose.onNodeWithContentDescription("Back to money").performClick()

        waitForDescription("Search purchases")
        searchBox.assertTextContains("brazil")
        shows("Quartz points, 30 pcs")
        shows("Amethyst clusters, 30 pcs", 0)
    }

    @Test
    fun thePurchaseSheEditsSoItNoLongerMatchesDropsOut() {
        log(quartz)
        log(amethyst)
        openMoney()
        search("brazil")

        waitFor("Quartz points").performClick()
        waitFor("Edit purchase")
        field("Notes").performScrollTo().performTextClearance()
        field("Notes").performTextInput("Order 1234 from the Peru seller")
        compose.onNodeWithText("Save").performClick()

        waitFor("No purchases match “brazil”")
        searchBox.assertTextContains("brazil")
    }

    @Test
    fun theSearchIsStillThereAfterAddingAPurchase() {
        log(quartz)
        openMoney()
        search("ebay")

        compose.onNodeWithText("Add purchase").performClick()
        waitFor("Item cost")
        field("Name").performTextInput("Citrine tumbles")
        field("Item cost").performScrollTo().performTextInput("50")
        field("Pieces").performScrollTo().performTextInput("10")
        compose.onNodeWithText("eBay").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()

        waitFor("Citrine tumbles, 10 pcs")
        searchBox.assertTextContains("ebay")
        shows("Quartz points, 30 pcs")
    }

    @Test
    fun theSearchIsStillThereAfterChangingTheYear() {
        log(quartz)
        log(amethyst.copy(date = "${thisYear - 1}-06-01"))
        openMoney()
        search("uruguay")
        waitForDescription("Year: $thisYear")

        compose.onNodeWithContentDescription("Year: $thisYear").performClick()
        compose.onNodeWithText("${thisYear - 1}").performClick()

        waitForDescription("Year: ${thisYear - 1}")
        searchBox.assertTextContains("uruguay")
        shows("Amethyst clusters, 30 pcs")
        shows("Quartz points, 30 pcs", 0)
    }
}
