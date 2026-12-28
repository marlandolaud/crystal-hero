package com.crystallistings.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.PurchaseChoice
import com.crystallistings.domain.UsedPurchase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/** The listing screen's Made from section: the purchases a listing uses, its other cost, and the total. */
@RunWith(AndroidJUnit4::class)
class MadeFromSectionTest {

    @get:Rule
    val compose = createComposeRule()

    private val restoration by lazy { StateRestorationTester(compose) }
    private val saved = mutableListOf<ListingForm>()
    private var newPurchases = 0
    private var newPurchase by mutableStateOf<String?>(null)

    private fun choice(id: String, title: String, pieceCost: String, available: Int) =
        PurchaseChoice(id, title, "$title · Alibaba ($available left)", BigDecimal(pieceCost), available)

    private val quartz = choice("quartz", "Quartz points, 30 pcs", "8.00", 3)
    private val chain = choice("chain", "Chains, 10 pcs", "1.50", 10)
    private val wrap = choice("wrap", "Bubble wrap, 100 pcs", "0.20", 100)
    private var choices by mutableStateOf<List<PurchaseChoice>?>(listOf(quartz, chain, wrap))

    private fun show(
        initial: ListingForm = ListingForm("Pendant"),
        errors: FormErrors = FormErrors(),
        savedPurchases: List<UsedPurchase> = emptyList(),
    ) = restoration.setContent {
        ListingScreen(
            initial = initial,
            errors = errors,
            status = null,
            onSave = { saved += it },
            onBack = {},
            purchases = choices,
            savedPurchases = savedPurchases,
            onNewPurchase = { newPurchases++ },
            newPurchase = newPurchase,
        )
    }

    private fun openPicker() = compose.onNodeWithText("From bulk purchase").performScrollTo().performClick()

    private fun add(purchase: PurchaseChoice) {
        openPicker()
        compose.onNodeWithText(purchase.label).performClick()
    }

    private fun button(description: String) = compose.onNodeWithContentDescription(description).performScrollTo()

    private fun assertTotal(total: String) = compose.onNodeWithTag("Total cost").performScrollTo().assertTextContains(total)

    private fun otherCost() = compose.onNode(hasText("Other cost") and hasSetTextAction()).performScrollTo()

    private fun savedForm(): ListingForm {
        compose.onNodeWithText("Save").performClick()
        return saved.last()
    }

    @Test
    fun aNewListingIsMadeFromNothingYet() {
        show()

        compose.onNodeWithText("Made from").assertDoesNotExist()
        compose.onNodeWithTag("Total cost").assertDoesNotExist()
        assertEquals(ListingForm("Pendant"), savedForm())
    }

    @Test
    fun purchasesAndAnOtherCostAddUpToTheTotal() {
        show()

        add(quartz)
        compose.onNodeWithText("Made from").assertExists()
        add(chain)
        assertTotal("$9.50")
        otherCost().performTextInput("0.75")
        assertTotal("$10.25")

        assertEquals(
            ListingForm("Pendant", purchases = listOf(PickedPurchase("quartz"), PickedPurchase("chain")), otherCost = "0.75"),
            savedForm(),
        )
    }

    @Test
    fun eachRowShowsItsPieceCostQuantityAndCost() {
        show(ListingForm("Pendant", purchases = listOf(PickedPurchase("chain", 2))))

        compose.onNodeWithText("Chains, 10 pcs").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("$1.50 each").assertIsDisplayed()
        compose.onNodeWithText("2").assertIsDisplayed()
        compose.onNodeWithTag("Cost of Chains, 10 pcs").assertTextContains("$3.00")
    }

    @Test
    fun theQuantityStopsAtOneAndAtThePiecesAvailable() {
        show()
        add(quartz)

        button("One fewer of Quartz points, 30 pcs").assertIsNotEnabled()
        repeat(2) { button("One more of Quartz points, 30 pcs").assertIsEnabled().performClick() }

        button("One more of Quartz points, 30 pcs").assertIsNotEnabled()
        assertTotal("$24.00")
        button("One fewer of Quartz points, 30 pcs").performClick()
        assertTotal("$16.00")
        assertEquals(listOf(PickedPurchase("quartz", 2)), savedForm().purchases)
    }

    @Test
    fun aRowCanBeRemovedAndIsThenOfferedAgain() {
        show()
        add(quartz)
        add(chain)

        button("Remove Quartz points, 30 pcs").performClick()

        compose.onNodeWithText("Quartz points, 30 pcs").assertDoesNotExist()
        assertTotal("$1.50")
        openPicker()
        compose.onNodeWithText(quartz.label).assertExists()
    }

    @Test
    fun thePickerLeavesOutPurchasesAlreadyAdded() {
        show()
        add(quartz)

        openPicker()

        compose.onNodeWithText(chain.label).assertExists()
        compose.onNodeWithText(quartz.label).assertDoesNotExist()
    }

    @Test
    fun newBulkPurchaseIsAskedForFromThePickerAndComesBackAddedOnce() {
        show()
        add(quartz)
        openPicker()
        compose.onNodeWithText("New bulk purchase", substring = true).performClick()
        assertEquals(1, newPurchases)

        newPurchase = "wrap"

        compose.onNodeWithText("Bubble wrap, 100 pcs").performScrollTo().assertIsDisplayed()
        assertTotal("$8.20")
        // Removed, it stays removed.
        button("Remove Bubble wrap, 100 pcs").performClick()
        assertEquals(listOf(PickedPurchase("quartz")), savedForm().purchases)
    }

    @Test
    fun aPurchaseNotOnThisPhoneKeepsItsQuantityAndPieceCostAndCanBeRemoved() {
        show(
            ListingForm("Pendant", purchases = listOf(PickedPurchase("gone", 2), PickedPurchase("chain"))),
            savedPurchases = listOf(UsedPurchase("gone", 2, BigDecimal("4.00")), UsedPurchase("chain", 1, BigDecimal("1.50"))),
        )

        compose.onNodeWithText("$4.00 each").performScrollTo().assertIsDisplayed()
        button("One more of A purchase not on this phone").assertIsNotEnabled()
        button("One fewer of A purchase not on this phone").assertIsNotEnabled()
        assertTotal("$9.50")

        button("Remove A purchase not on this phone").performClick()
        assertTotal("$1.50")
    }

    @Test
    fun nothingIsSaidOfItsPurchasesUntilTheyHaveBeenRead() {
        choices = null
        show(ListingForm("Pendant", purchases = listOf(PickedPurchase("quartz"))))
        compose.onNodeWithText("A purchase not on this phone").assertDoesNotExist()
        compose.onNodeWithTag("Total cost").assertDoesNotExist()

        choices = listOf(quartz)

        compose.onNodeWithText("Quartz points, 30 pcs").assertExists()
        assertTotal("$8.00")
    }

    @Test
    fun aPieceCostThatIsntKnownLeavesTheTotalUnknown() {
        show(
            ListingForm("Pendant", purchases = listOf(PickedPurchase("gone")), otherCost = "2"),
            savedPurchases = listOf(UsedPurchase("gone", 1, null)),
        )

        compose.onNodeWithText("Piece cost unknown").performScrollTo().assertIsDisplayed()
        assertTotal("Unknown")
    }

    @Test
    fun anOtherCostThatIsntMoneySaysSo() {
        show(errors = FormErrors(otherCost = "Enter a cost like 8 or 8.50"))

        compose.onNodeWithText("Enter a cost like 8 or 8.50").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whatSheChoseSurvivesTurningThePhone() {
        show(ListingForm("Pendant", purchases = listOf(PickedPurchase("quartz")), otherCost = "1"))
        add(chain)
        button("One more of Chains, 10 pcs").performClick()
        otherCost().performTextClearance()

        restoration.emulateSavedInstanceStateRestore()

        assertTotal("$11.00")
        assertEquals(listOf(PickedPurchase("quartz"), PickedPurchase("chain", 2)), savedForm().purchases)
    }
}
