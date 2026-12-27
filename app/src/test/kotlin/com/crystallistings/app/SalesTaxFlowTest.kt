package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.domain.Purchase
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal

/** Integration: her sales tax rate through the real app, from Settings and the form to the purchases it fills in. */
@RunWith(AndroidJUnit4::class)
class SalesTaxFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication

    @Before
    fun useFakes() {
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.sambaShare = FakeShare()
    }

    /** The rate as a fresh start of the app would read it. */
    private fun rateAfterRestart(): BigDecimal? =
        SettingsStore(app.getSharedPreferences("settings", Context.MODE_PRIVATE)) { error("no password needed") }.salesTaxRate

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onAllNodes(hasText(text, substring = substring))[0]
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun typedIn(label: String): String? =
        field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    private fun retype(label: String, text: String) = field(label).performScrollTo().performTextReplacement(text)

    private fun back(description: String) {
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Sales tax rate")
    }

    private fun setRateInSettings(rate: String) {
        openSettings()
        retype("Sales tax rate", rate)
        back("Back to listings")
    }

    private fun openMoney() = compose.onNodeWithContentDescription("Money and profit").performClick()

    private fun openAddPurchase() {
        openMoney()
        waitFor("Add purchase").performClick()
        waitFor("Item cost")
    }

    private fun logPurchase(): Purchase = (
        app.purchases.add(PurchaseForm(name = "Quartz points", date = "2026-11-28", itemCost = "200", salesTax = "2.25", pieces = "30"))
            as PurchaseResult.Saved
        ).purchase

    private fun purchaseJson(): String =
        File(app.filesDir, "Purchases").walk().single { it.name == "purchase.json" }.readText()

    @Test
    fun aRateSetInSettingsIsKeptAndShownAgain() {
        openSettings()
        assertEquals("", typedIn("Sales tax rate"))
        retype("Sales tax rate", "8.50")
        compose.waitForIdle()

        assertEquals(0, BigDecimal("8.5").compareTo(rateAfterRestart()))
        back("Back to listings")
        openSettings()
        assertEquals("8.5", typedIn("Sales tax rate"))
    }

    @Test
    fun aBadRateInSettingsSaysSoAndKeepsTheLastValidOne() {
        app.settings.salesTaxRate = BigDecimal("8.25")
        openSettings()

        retype("Sales tax rate", "100")

        waitFor("Enter a rate like 8.25").performScrollTo().assertIsDisplayed()
        assertEquals("100", typedIn("Sales tax rate"))
        assertEquals(BigDecimal("8.25"), rateAfterRestart())

        retype("Sales tax rate", "9")
        compose.onAllNodes(hasText("Enter a rate like 8.25")).assertCountEquals(0)
        assertEquals(BigDecimal("9"), rateAfterRestart())
    }

    @Test
    fun clearingTheRateInSettingsBringsBackSetTaxRate() {
        app.settings.salesTaxRate = BigDecimal("8.25")

        setRateInSettings("")

        assertNull(rateAfterRestart())
        openAddPurchase()
        waitFor("Set tax rate").assertIsEnabled()
    }

    @Test
    fun clearingTheRateIsNotAnError() {
        app.settings.salesTaxRate = BigDecimal("8.25")
        openSettings()

        retype("Sales tax rate", "")

        compose.onAllNodes(hasText("Enter a rate like 8.25")).assertCountEquals(0)
    }

    @Test
    fun aRateSetInSettingsFillsInTheTaxInAddPurchaseFromMoney() {
        setRateInSettings("8.25")
        openAddPurchase()
        retype("Item cost", "180")

        waitFor("Fill 8.25%").performScrollTo().performClick()

        assertEquals("14.85", typedIn("Sales tax"))
    }

    @Test
    fun aRateSetInSettingsFillsInTheTaxInAddPurchaseFromAListing() {
        setRateInSettings("8.25")
        waitFor("New listing").performClick()
        waitFor("From bulk purchase").performScrollTo().performClick()
        waitFor("New bulk purchase", substring = true).performClick()
        waitFor("Item cost")
        retype("Item cost", "180")

        waitFor("Fill 8.25%").performScrollTo().performClick()

        assertEquals("14.85", typedIn("Sales tax"))
    }

    @Test
    fun aRateSetInSettingsFillsInTheTaxInEditPurchase() {
        val purchase = logPurchase()
        setRateInSettings("8.25")
        openMoney()
        waitFor("Quartz points, 30 pcs").performClick()

        waitFor("Fill 8.25%").performScrollTo().performClick()
        assertEquals("16.50", typedIn("Sales tax"))
        compose.onNodeWithText("Save").performClick()

        waitFor("$216.50")
        assertEquals(BigDecimal("16.50"), app.purchases.get(purchase.id)!!.salesTax)
    }

    @Test
    fun aRateSetFromTheFormIsKeptForTheNextPurchaseAndShownInSettings() {
        openAddPurchase()
        waitFor("Set tax rate").performScrollTo().performClick()
        field("Sales tax rate").performTextInput("8.25")
        compose.onNodeWithText("Save rate").performClick()
        waitFor("Fill 8.25%")

        back("Back to money")
        waitFor("Add purchase").performClick()
        waitFor("Fill 8.25%")
        back("Back to money")
        back("Back to listings")
        openSettings()

        assertEquals("8.25", typedIn("Sales tax rate"))
        assertEquals(BigDecimal("8.25"), rateAfterRestart())
    }

    @Test
    fun aRateSetFromEditPurchaseIsKept() {
        logPurchase()
        openMoney()
        waitFor("Quartz points, 30 pcs").performClick()
        waitFor("Set tax rate").performScrollTo().performClick()
        field("Sales tax rate").performTextInput("8.25")
        compose.onNodeWithText("Save rate").performClick()

        waitFor("Fill 8.25%")
        assertEquals("16.50", typedIn("Sales tax"))
        assertEquals(BigDecimal("8.25"), rateAfterRestart())
    }

    @Test
    fun turningThePhoneKeepsTheDialogAndTheForm() {
        openAddPurchase()
        retype("Item cost", "180")
        waitFor("Set tax rate").performScrollTo().performClick()
        field("Sales tax rate").performTextInput("8.25")

        compose.activityRule.scenario.recreate()

        waitFor("Save rate")
        assertEquals("8.25", typedIn("Sales tax rate"))
        compose.onNodeWithText("Save rate").performClick()
        waitFor("Fill 8.25%")
        assertEquals("180", typedIn("Item cost"))
        assertEquals("14.85", typedIn("Sales tax"))
    }

    @Test
    fun changingTheRateLeavesASavedPurchaseAsItWas() {
        app.settings.salesTaxRate = BigDecimal("8.25")
        openAddPurchase()
        retype("Item cost", "180")
        retype("Pieces", "10")
        waitFor("Fill 8.25%").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        waitFor("$194.85")
        val saved = purchaseJson()
        back("Back to listings")

        setRateInSettings("10")

        assertEquals(BigDecimal("10"), rateAfterRestart())
        assertEquals(saved, purchaseJson())
        assertEquals(BigDecimal("14.85"), app.purchases.all().single().salesTax)
    }
}
