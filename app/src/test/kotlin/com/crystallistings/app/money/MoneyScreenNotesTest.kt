package com.crystallistings.app.money

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Her notes on each purchase in Money's Bulk purchases list. */
@RunWith(AndroidJUnit4::class)
class MoneyScreenNotesTest {

    @get:Rule
    val compose = createComposeRule()

    private val quartz = PurchaseSummary(
        id = "p1q2",
        title = "Quartz points, 30 pcs",
        meta = "Alibaba · Nov 28 · $8.00 each · 30 left",
        total = "$240.00",
        madeFrom = listOf("Clear quartz point"),
        notes = "Order 1234 from the Brazil seller.\nTwo arrived chipped; she refunded $10 for them.\nAsk about amethyst next time.",
    )

    private fun show(vararg purchases: PurchaseSummary) =
        compose.setContent { MoneyScreen(purchases.toList(), onBack = {}, onAddPurchase = {}) }

    @Test
    fun aPurchasesNotesShowInFullWithTheirLineBreaks() {
        show(quartz)

        val notes = compose.onNodeWithText(quartz.notes).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        notes.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        // Robolectric measures width oddly, so only height says whether lines were cut off.
        assertFalse("notes are cut off", layout.didOverflowHeight)
        assertTrue("every line she typed shows", layout.lineCount >= 3)
    }

    @Test
    fun aPurchaseWithoutNotesShowsNoNotesLine() {
        show(quartz.copy(notes = ""))

        assertEquals(0, compose.onAllNodes(hasText("") and !hasSetTextAction()).fetchSemanticsNodes().size)
        compose.onNodeWithText("Listed: Clear quartz point").assertExists()
    }
}
