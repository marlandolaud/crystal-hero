package com.crystallistings.app.money

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseErrors
import com.crystallistings.domain.PurchaseForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowDialog
import java.math.BigDecimal

/** The button by Sales tax on the purchase form: filling the tax in from her rate, and setting the rate. */
@RunWith(AndroidJUnit4::class)
class SalesTaxOnFormTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var rate by mutableStateOf<BigDecimal?>(null)

    @Composable
    private fun Form(initial: PurchaseForm) = AddPurchaseScreen(
        initial = initial,
        errors = PurchaseErrors(),
        receipt = null,
        onPickReceipt = {},
        onSave = {},
        onBack = {},
        salesTaxRate = rate,
        onSaveSalesTaxRate = { rate = it },
    )

    private fun show(itemCost: String = "180", salesTax: String = "", rate: String? = "8.25") {
        this.rate = rate?.toBigDecimal()
        compose.setContent { Form(PurchaseForm(itemCost = itemCost, salesTax = salesTax, pieces = "10")) }
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun typedIn(label: String): String? =
        field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    private fun button(text: String): SemanticsNodeInteraction = compose.onNodeWithText(text).performScrollTo()

    private fun assertDialogClosed() = compose.onAllNodes(hasText("Save rate")).assertCountEquals(0)

    @Test
    fun theButtonFillsInTheTaxAndTheTotalFollows() {
        show()

        button("Fill 8.25%").performClick()

        assertEquals("14.85", typedIn("Sales tax"))
        compose.onNodeWithText("Total $194.85 · $19.49 each").assertExists()
    }

    @Test
    fun theButtonShowsTheRateWithoutTrailingZeros() {
        show(rate = "8.50")

        button("Fill 8.5%").assertIsEnabled()
    }

    @Test
    fun theButtonIsReadOutAsFillingInSalesTax() {
        show()

        compose.onNodeWithContentDescription("Fill in sales tax at 8.25%").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theButtonReplacesAnAmountSheTyped() {
        show(salesTax = "99")

        button("Fill 8.25%").performClick()

        assertEquals("14.85", typedIn("Sales tax"))
    }

    @Test
    fun theFilledAmountCanBeEdited() {
        show()
        button("Fill 8.25%").performClick()

        field("Sales tax").performTextReplacement("15")

        assertEquals("15", typedIn("Sales tax"))
        compose.onNodeWithText("Total $195.00 · $19.50 each").assertExists()
    }

    @Test
    fun theButtonIsDisabledWithoutAValidItemCost() {
        show(itemCost = "")
        button("Fill 8.25%").assertIsNotEnabled()

        field("Item cost").performTextReplacement("abc")
        button("Fill 8.25%").assertIsNotEnabled()

        field("Item cost").performTextReplacement("$180")
        button("Fill 8.25%").assertIsEnabled()
    }

    @Test
    fun changingTheItemCostOrTheRateLeavesTheTaxAlone() {
        show()
        button("Fill 8.25%").performClick()

        field("Item cost").performTextReplacement("200")
        assertEquals("14.85", typedIn("Sales tax"))

        rate = BigDecimal("9")
        button("Fill 9%").assertIsEnabled()
        assertEquals("14.85", typedIn("Sales tax"))
    }

    @Test
    fun withNoRateTheDialogSavesOneAndFillsInTheTax() {
        show(rate = null)

        button("Set tax rate").performClick()
        field("Sales tax rate").performTextReplacement("8.25")
        compose.onNodeWithText("Save rate").performClick()

        assertDialogClosed()
        assertEquals(BigDecimal("8.25"), rate)
        assertEquals("14.85", typedIn("Sales tax"))
        button("Fill 8.25%").assertIsEnabled()
    }

    @Test
    fun withoutAnItemCostTheRateIsSavedAndTheTaxLeftAlone() {
        show(itemCost = "", salesTax = "5", rate = null)

        button("Set tax rate").assertIsEnabled().performClick()
        field("Sales tax rate").performTextReplacement("8.25")
        compose.onNodeWithText("Save rate").performClick()

        assertDialogClosed()
        assertEquals(BigDecimal("8.25"), rate)
        assertEquals("5", typedIn("Sales tax"))
        button("Fill 8.25%").assertIsNotEnabled()
    }

    @Test
    fun aBadRateIsRefusedAndTheDialogStaysOpen() {
        show(rate = null)
        button("Set tax rate").performClick()
        compose.onAllNodes(hasText("Enter a rate like 8.25")).assertCountEquals(0)

        field("Sales tax rate").performTextReplacement("100")
        compose.onNodeWithText("Save rate").performClick()

        compose.onNodeWithText("Enter a rate like 8.25", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Save rate").assertIsDisplayed()
        assertNull(rate)
        assertEquals("", typedIn("Sales tax"))

        // The error goes as she corrects it.
        field("Sales tax rate").performTextReplacement("10")
        compose.onAllNodes(hasText("Enter a rate like 8.25"), useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Save rate").performClick()
        assertEquals(BigDecimal("10"), rate)
        assertEquals("18.00", typedIn("Sales tax"))
    }

    @Test
    fun cancelChangesNothing() {
        show(salesTax = "5", rate = null)
        field("Name").performTextReplacement("Quartz points")
        button("Set tax rate").performClick()
        field("Sales tax rate").performTextReplacement("8.25")

        compose.onNodeWithText("Cancel").performClick()

        assertDialogClosed()
        assertNull(rate)
        assertEquals("5", typedIn("Sales tax"))
        assertEquals("Quartz points", typedIn("Name"))
        // Opened again, it starts blank.
        button("Set tax rate").performClick()
        assertEquals("", typedIn("Sales tax rate"))
    }

    @Test
    fun backClosesTheDialogAndChangesNothing() {
        show(salesTax = "5", rate = null)
        button("Set tax rate").performClick()
        field("Sales tax rate").performTextReplacement("8.25")

        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }

        assertDialogClosed()
        assertNull(rate)
        assertEquals("5", typedIn("Sales tax"))
    }

    @Test
    fun theFormAndTheDialogSurviveARotation() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Form(PurchaseForm(itemCost = "180")) }
        field("Name").performTextReplacement("Quartz points")
        button("Set tax rate").performClick()
        field("Sales tax rate").performTextReplacement("8.25")

        restoration.emulateSavedInstanceStateRestore()

        assertEquals("8.25", typedIn("Sales tax rate"))
        assertEquals("Quartz points", typedIn("Name"))
        compose.onNodeWithText("Save rate").performClick()
        assertEquals("14.85", typedIn("Sales tax"))
    }
}
