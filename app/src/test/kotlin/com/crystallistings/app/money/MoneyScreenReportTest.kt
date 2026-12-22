package com.crystallistings.app.money

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.moneyTotals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneOffset

/** The Year-end report button at the foot of the Money screen. */
@RunWith(AndroidJUnit4::class)
class MoneyScreenReportTest {

    @get:Rule
    val compose = createComposeRule()

    private val year = MoneyYear(2026, listOf(2026), moneyTotals(emptyList(), 2026, LocalDate.parse("2026-12-22"), ZoneOffset.UTC))

    private fun show(report: ReportState = ReportState.None, year: MoneyYear? = this.year, onReport: () -> Unit = {}) =
        compose.setContent {
            MoneyScreen(emptyList(), onBack = {}, onAddPurchase = {}, year = year, onYearEndReport = onReport, report = report)
        }

    @Test
    fun tappingYearEndReportAsksForIt() {
        var asked = 0
        show(onReport = { asked++ })

        compose.onNodeWithText("Year-end report (CSV + PDF)").performScrollTo().assertIsEnabled().performClick()

        assertEquals(1, asked)
    }

    @Test
    fun whileTheReportIsMadeTheButtonIsOffAndSaysSo() {
        show(ReportState.Making)

        compose.onNodeWithText("Making the report…").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun whatCameOfTheReportIsShownUnderTheButton() {
        show(ReportState.Done("Saved on the phone. A copy goes to the share, in Reports/2026."))

        compose.onNodeWithText("Saved on the phone. A copy goes to the share, in Reports/2026.").performScrollTo()
        compose.onNodeWithText("Year-end report (CSV + PDF)").assertIsEnabled()
    }

    @Test
    fun beforeTheYearIsReadThereIsNoButton() {
        show(year = null)

        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("Year-end report (CSV + PDF)")).fetchSemanticsNodes().size)
    }
}
