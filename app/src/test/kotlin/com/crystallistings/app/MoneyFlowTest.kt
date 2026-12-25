package com.crystallistings.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Purchases
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate

/** Integration: the Money screen and Add purchase through the real app, with purchases kept as real folders. */
@RunWith(AndroidJUnit4::class)
class MoneyFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private val purchasesFolder get() = File(app.filesDir, "Purchases")

    /** The purchases as a fresh start of the app would read them from the phone. */
    private fun purchasesOnPhone() = Purchases(purchasesFolder, Clock.systemDefaultZone()).all()

    private fun waitForDescription(description: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text, substring = true)
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun type(label: String, text: String) = field(label).performScrollTo().performTextInput(text)

    private fun openMoney() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Bulk purchases")
    }

    private fun openAddPurchase() {
        openMoney()
        compose.onNodeWithText("Add purchase").performClick()
        waitFor("Item cost")
    }

    private fun fillQuartz() {
        type("Name", "Quartz points")
        type("Item cost", "180")
        type("Shipping", "35.50")
        type("Import duties or customs fees", "12.25")
        type("Sales tax", "12.25")
        type("Pieces", "30")
        type("Notes", "Order 1234")
    }

    private fun save() = compose.onNodeWithText("Save").performClick()

    @Test
    fun moneyOpensFromListingsWithNoPurchasesYet() {
        openMoney()

        compose.onNodeWithText("No purchases yet", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Add purchase").assertIsDisplayed()
    }

    @Test
    fun addPurchaseStartsOnTodayFromAlibaba() {
        openAddPurchase()

        field("Date bought").assertTextContains(LocalDate.now().toString())
        compose.onNodeWithText("Alibaba").assertIsDisplayed()
    }

    @Test
    fun theFormShowsTheTotalAndCostPerPieceAsSheTypes() {
        openAddPurchase()
        fillQuartz()

        waitFor("Total $240.00").assertIsDisplayed()
        waitFor("$8.00 each").assertIsDisplayed()
    }

    @Test
    fun aSavedPurchaseIsListedOnMoneyAndKeptOnThePhone() {
        openAddPurchase()
        fillQuartz()
        save()

        waitFor("Quartz points, 30 pcs").assertIsDisplayed()
        val today = LocalDate.now()
        val shortDate = today.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.ENGLISH))
        compose.onNodeWithText("Alibaba · $shortDate · $8.00 each · 30 left").assertIsDisplayed()
        compose.onNodeWithText("$240.00").assertIsDisplayed()
        val saved = purchasesOnPhone().single()
        assertEquals("Order 1234", saved.notes)
        assertEquals(BigDecimal("240.00"), saved.total)
        assertNull(saved.receipt)
    }

    @Test
    fun herOwnCostPerPieceIsKept() {
        openAddPurchase()
        fillQuartz()
        type("Cost per piece", "12")
        save()

        waitFor("$12.00 each").assertIsDisplayed()
        assertEquals(BigDecimal("12"), purchasesOnPhone().single().costPerPiece)
    }

    @Test
    fun theSupplierCanBeEbayOrOther() {
        openAddPurchase()
        fillQuartz()
        compose.onNodeWithText("eBay").performScrollTo().performClick()
        save()

        waitFor("eBay · ").assertIsDisplayed()
    }

    @Test
    fun anIncompletePurchaseSaysWhatIsMissingAndSavesNothing() {
        openAddPurchase()
        type("Shipping", "lots")
        save()

        waitFor("Enter what the pieces cost").assertIsDisplayed()
        compose.onNodeWithText("Enter an amount like 12 or 12.50").assertIsDisplayed()
        compose.onNodeWithText("Enter how many pieces, like 30").assertIsDisplayed()
        assertFalse(purchasesFolder.exists() && purchasesOnPhone().isNotEmpty())
    }

    @Test
    fun theReceiptPickedIsStoredWithThePurchase() {
        openAddPurchase()
        fillQuartz()
        val picked = File(app.cacheDir, "screenshot.png").apply { writeBytes(receiptPng) }

        compose.onNodeWithText("Add receipt").performScrollTo().performClick()
        answerPicker(Uri.fromFile(picked))
        waitForDescription("Receipt")
        compose.onNodeWithContentDescription("Receipt").performScrollTo().assertIsDisplayed()
        save()

        waitFor("Quartz points, 30 pcs")
        val saved = purchasesOnPhone().single()
        val receipt = File(purchasesFolder.listFiles()!!.single(), saved.receipt!!)
        assertArrayEquals(receiptPng, receipt.readBytes())
        assertTrue(receipt.canonicalPath.startsWith(app.filesDir.canonicalPath))
    }

    @Test
    fun backingOutOfThePickerAddsNoReceipt() {
        openAddPurchase()
        fillQuartz()
        compose.onNodeWithText("Add receipt").performScrollTo().performClick()
        answerPicker(null)
        save()

        waitFor("Quartz points, 30 pcs")
        assertNull(purchasesOnPhone().single().receipt)
    }

    @Test
    fun purchasesAreListedNewestFirst() {
        openAddPurchase()
        fillQuartz()
        save()
        waitFor("Quartz points, 30 pcs")
        compose.onNodeWithText("Add purchase").performClick()
        waitFor("Item cost")
        field("Date bought").performTextClearance()
        type("Date bought", "2025-10-14")
        type("Name", "Amethyst clusters")
        type("Item cost", "77.50")
        type("Pieces", "5")
        save()

        waitFor("Amethyst clusters, 5 pcs")
        val top = { text: String -> compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top }
        assertTrue(top("Quartz points, 30 pcs") < top("Amethyst clusters, 5 pcs"))
    }

    @Test
    fun backFromAddPurchaseSavesNothing() {
        openAddPurchase()
        fillQuartz()
        compose.onNodeWithContentDescription("Back to money").performClick()

        waitFor("No purchases yet")
        assertTrue(!purchasesFolder.exists() || purchasesOnPhone().isEmpty())
    }

    @Test
    fun aReceiptThatCantBeReadIsSaidAndNothingIsSaved() {
        openAddPurchase()
        fillQuartz()
        compose.onNodeWithText("Add receipt").performScrollTo().performClick()
        answerPicker(Uri.fromFile(File(app.cacheDir, "deleted-meanwhile.png")))
        waitFor("Change receipt")
        save()

        waitFor("Couldn't read that receipt").assertIsDisplayed()
        assertTrue(purchasesOnPhone().isEmpty())
        assertTrue(purchasesFolder.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun whatSheTypedSurvivesTurningThePhone() {
        openAddPurchase()
        fillQuartz()
        compose.onNodeWithText("Other").performScrollTo().performClick()

        compose.activityRule.scenario.recreate()

        waitFor("Total $240.00").assertIsDisplayed()
        field("Name").assertTextContains("Quartz points")
        save()
        waitFor("Other · ").assertIsDisplayed()
    }

    /** Answers the photo picker the app opened, as if she picked [uri] (or backed out, when null). */
    private fun answerPicker(uri: Uri?) {
        val shadow = shadowOf(compose.activity)
        var request: Intent? = null
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Save")).fetchSemanticsNodes()
            request = shadow.nextStartedActivityForResult?.intent
            request != null
        }
        assertTrue(request!!.action == MediaStore.ACTION_PICK_IMAGES || request!!.action == Intent.ACTION_OPEN_DOCUMENT)
        if (uri == null) {
            shadow.receiveResult(request, Activity.RESULT_CANCELED, null)
        } else {
            shadow.receiveResult(request, Activity.RESULT_OK, Intent().setData(uri))
        }
    }
}
