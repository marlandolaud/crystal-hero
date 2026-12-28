package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal

/** What the listing screen's Made from section shows while she types. */
class MadeFromFiguresTest {

    private fun choice(id: String, title: String, pieceCost: String, available: Int) =
        PurchaseChoice(id, title, "$title ($available left)", BigDecimal(pieceCost), available)

    private val quartz = choice("quartz", "Quartz points, 30 pcs", "8.00", 3)
    private val chain = choice("chain", "Chains, 10 pcs", "1.50", 10)
    private val wrap = choice("wrap", "Bubble wrap, 100 pcs", "0.20", 100)
    private val choices = listOf(quartz, chain, wrap)

    private fun figures(vararg picked: PickedPurchase, otherCost: String = "", saved: List<UsedPurchase> = emptyList()) =
        madeFromFigures(ListingForm("", purchases = picked.toList(), otherCost = otherCost), choices, saved)

    @Test
    fun `each purchase has a row with its piece cost, quantity, limit and cost`() {
        assertEquals(
            listOf(
                MadeFromRow("quartz", "Quartz points, 30 pcs", "$8.00", quantity = 1, most = 3, cost = "$8.00"),
                MadeFromRow("chain", "Chains, 10 pcs", "$1.50", quantity = 2, most = 10, cost = "$3.00"),
            ),
            figures(PickedPurchase("quartz"), PickedPurchase("chain", 2)).rows,
        )
    }

    @Test
    fun `the total adds up the purchases and the other cost`() {
        assertEquals("$9.70", figures(PickedPurchase("quartz"), PickedPurchase("chain"), PickedPurchase("wrap")).total)
        assertEquals("$11.95", figures(PickedPurchase("quartz"), PickedPurchase("chain"), PickedPurchase("wrap"), otherCost = "$2.25").total)
        assertEquals("$2.50", figures(otherCost = " 2.5 ").total)
    }

    @Test
    fun `there is no total with nothing given`() {
        assertEquals(null, figures().total)
    }

    @Test
    fun `the total is unknown while the other cost isn't money or a piece cost isn't known`() {
        assertEquals("Unknown", figures(PickedPurchase("quartz"), otherCost = "lots").total)
        assertEquals("Unknown", figures(otherCost = "lots").total)
        assertEquals("Unknown", figures(PickedPurchase("quartz"), PickedPurchase("gone"), otherCost = "2").total)
    }

    @Test
    fun `a purchase not on this phone keeps its saved quantity and piece cost`() {
        val saved = listOf(UsedPurchase("gone", 2, BigDecimal("4.00")))

        val figures = figures(PickedPurchase("gone", 2), saved = saved)

        assertEquals(
            listOf(MadeFromRow("gone", "A purchase not on this phone", "$4.00", quantity = 2, most = null, cost = "$8.00")),
            figures.rows,
        )
        assertEquals("$8.00", figures.total)
    }

    @Test
    fun `a purchase not on this phone whose piece cost was never known shows none`() {
        assertEquals(
            listOf(MadeFromRow("gone", "A purchase not on this phone", null, quantity = 1, most = null, cost = null)),
            figures(PickedPurchase("gone"), saved = listOf(UsedPurchase("gone", 1, null))).rows,
        )
    }

    @Test
    fun `purchases already in the list aren't offered`() {
        assertEquals(listOf(quartz, wrap), figures(PickedPurchase("chain")).offered)
        assertEquals(choices, figures().offered)
    }
}
