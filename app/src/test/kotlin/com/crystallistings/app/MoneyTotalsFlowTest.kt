package com.crystallistings.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.PickedPurchase
import com.crystallistings.domain.Platform
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.PurchaseResult
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SaveResult
import org.junit.After
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.concurrent.Executors

/** Integration: the totals at the top of the Money screen, from sales kept in real listing folders. */
@RunWith(AndroidJUnit4::class)
class MoneyTotalsFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()

    private val thisYear = LocalDate.now().year
    private val lastYear = thisYear - 1

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun close() {
        scenario?.close()
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodes(hasText(text))[0]
    }

    private fun shows(text: String) = waitFor(text).performScrollTo().assertIsDisplayed()

    private fun listing(form: ListingForm, sale: SaleForm? = null) = onWorkerThread {
        val id = (app.listings.create(form) as SaveResult.Saved).listing.id
        sale?.let { app.listings.markSold(id, it) }
    }

    /**
     * This year: a quartz point (a piece of a $240, 30-piece lot: $8.00) sold on Depop for 24.00 + 5.50 shipping
     * charged, fees 3.10, shipping paid 4.20; a geode (cost 15.50) sold on Facebook Marketplace for 45.00; and a
     * second quartz point unsold. Last year: an agate slice (cost 10.00) sold on eBay for 50.00, fees 6.50.
     */
    private fun seed() {
        val lot = onWorkerThread {
            (app.purchases.add(PurchaseForm(date = "$thisYear-01-01", itemCost = "240", pieces = "30")) as PurchaseResult.Saved)
                .purchase.id
        }
        val newYear = "$thisYear-01-01"
        listing(
            ListingForm("Quartz point", purchases = listOf(PickedPurchase(lot))),
            SaleForm(newYear, Platform.Depop, "24.00", shippingCharged = "5.50", fees = "3.10", shippingPaid = "4.20"),
        )
        listing(ListingForm("Geode", otherCost = "15.50"), SaleForm(newYear, Platform.FacebookMarketplace, "45.00"))
        listing(ListingForm("Quartz point", purchases = listOf(PickedPurchase(lot))))
        listing(ListingForm("Agate slice", otherCost = "10"), SaleForm("$lastYear-12-30", Platform.Ebay, "50", fees = "6.50"))
    }

    private fun openMoney() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Bulk purchases")
    }

    @Test
    fun theTotalsAddUpThisYearsSales() {
        seed()
        openMoney()

        // Gross 29.50 + 45.00 = 74.50; fees + shipping 3.10 + 4.20 = 7.30; cost 8.00 + 15.50 = 23.50.
        shows("Profit, year to date")
        shows("$43.70")
        shows("$74.50")
        shows("$7.30")
        shows("$23.50")
        shows("Unsold stock on hand: $8.00 at cost")
    }

    @Test
    fun grossSalesAreShownPerPlatformWithTheNumberOfSales() {
        seed()
        openMoney()

        shows("Gross sales by platform")
        shows("Facebook Marketplace")
        shows("$45.00 · 1 sale")
        shows("Depop")
        shows("$29.50 · 1 sale")
    }

    @Test
    fun theMonthsAreBrokenDown() {
        seed()
        openMoney()

        shows("By month")
        shows("January")
        shows("2 sales · Profit $43.70")
    }

    @Test
    fun theYearPickerSwitchesEveryFigureToThatYear() {
        seed()
        openMoney()
        waitFor("$43.70")

        compose.onNodeWithContentDescription("Year: $thisYear").performClick()
        waitFor("$lastYear").performClick()

        // 50.00 − 6.50 − 10.00; nothing listed by the end of last year was left unsold.
        shows("Profit, $lastYear")
        shows("$33.50")
        shows("$6.50")
        shows("$10.00")
        shows("eBay")
        shows("$50.00 · 1 sale")
        shows("December")
        shows("Unsold stock at the end of $lastYear: $0.00 at cost")
        compose.onNodeWithContentDescription("Year: $lastYear").assertIsDisplayed()
    }

    @Test
    fun aYearWithNoSalesSaysSo() {
        openMoney()

        shows("No sales in $thisYear yet.")
        shows("Unsold stock on hand: $0.00 at cost")
    }

    @Test
    fun salesWithNoCostAreFlagged() {
        listing(ListingForm("Mystery stone"), SaleForm("$thisYear-01-01", Platform.Etsy, "12"))
        openMoney()

        shows("1 sale has no cost on the listing, so profit is too high until one is added.")
    }
}
