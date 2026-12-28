package com.crystallistings.app

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.Platform
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SaveResult
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** UI test on a real device or emulator: the Money screen's totals, this year and last. */
@RunWith(AndroidJUnit4::class)
class MoneyTotalsDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val thisYear = LocalDate.now().year
    private val lastYear = thisYear - 1

    /**
     * Starts with a $8 piece sold on Depop this year for 24.00, fees 3.00; a $15.50 one sold on Etsy last year for
     * 40.00; and a $6 one unsold. Ends with none, so other device tests see a clean app.
     */
    private val sales = object : ExternalResource() {
        override fun before() {
            clear()
            sold(ListingForm("Quartz necklace", otherCost = "8"), SaleForm("$thisYear-01-01", Platform.Depop, "24", fees = "3"))
            sold(ListingForm("Geode", otherCost = "15.50"), SaleForm("$lastYear-06-15", Platform.Etsy, "40"))
            app.listings.create(ListingForm("Amethyst ring", otherCost = "6"))
        }

        override fun after() = clear()

        private fun sold(form: ListingForm, sale: SaleForm) {
            val id = (app.listings.create(form) as SaveResult.Saved).listing.id
            app.listings.markSold(id, sale)
        }

        private fun clear() {
            File(app.filesDir, "Crystals").deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(sales).around(compose)

    private fun shows(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText(text))[0].performScrollTo()
    }

    @Test
    fun theTotalsShowThisYearThenLastYear() {
        compose.onNodeWithContentDescription("Money and profit").performClick()

        // 24.00 − 3.00 − 8.00. The geode sold last year, so only the ring is stock on hand.
        shows("Profit, year to date")
        shows("$13.00")
        shows("$24.00 · 1 sale")
        shows("Unsold stock on hand: $6.00 at cost")

        compose.onNodeWithContentDescription("Year: $thisYear").performClick()
        compose.onAllNodes(hasText("$lastYear"))[0].performClick()

        // 40.00 − 15.50
        shows("Profit, $lastYear")
        shows("$24.50")
        shows("Etsy")
        shows("$40.00 · 1 sale")
        shows("June")
    }
}
