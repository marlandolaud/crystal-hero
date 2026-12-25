package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.system.measureTimeMillis

/** Search on the Money screen's Bulk purchases list. */
class PurchaseSearchTest {

    private fun purchase(
        title: String,
        supplier: String = "Alibaba",
        notes: String = "",
        madeFrom: List<String> = emptyList(),
    ) = PurchaseSummary(
        id = title.lowercase().replace(' ', '-'),
        title = title,
        meta = "$supplier · Nov 28 · $8.00 each · 30 left",
        total = "$240.00",
        madeFrom = madeFrom,
        notes = notes,
        supplier = supplier,
    )

    private fun titles(purchases: List<PurchaseSummary>, search: String) = purchases.matching(search).map { it.title }

    @Test
    fun `a typed word finds purchases with a title word starting with it`() {
        val purchases = listOf(purchase("Amethyst clusters"), purchase("Quartz points"))

        assertEquals(listOf("Amethyst clusters"), titles(purchases, "ame"))
    }

    @Test
    fun `every typed word has to start a word`() {
        val purchases = listOf(purchase("Rose quartz tumbles"), purchase("Quartz points"), purchase("Rose gold wire"))

        assertEquals(listOf("Rose quartz tumbles"), titles(purchases, "rose qua"))
    }

    @Test
    fun `a word in the supplier finds the purchase`() {
        val purchases = listOf(purchase("Quartz points", supplier = "eBay"), purchase("Citrine", supplier = "Alibaba"))

        assertEquals(listOf("Quartz points"), titles(purchases, "EBAY"))
    }

    @Test
    fun `a word in her notes finds the purchase`() {
        val purchases = listOf(
            purchase("Quartz points", notes = "Order 1234 from the Brazil seller.\nTwo arrived chipped."),
            purchase("Citrine", notes = "Arrived fine"),
        )

        assertEquals(listOf("Quartz points"), titles(purchases, "brazil"))
    }

    @Test
    fun `a word in the title of a listing made from it finds the purchase`() {
        val purchases = listOf(
            purchase("Quartz points", madeFrom = listOf("Clear quartz point", "Quartz pendant")),
            purchase("Citrine", madeFrom = listOf("Citrine tower")),
        )

        assertEquals(listOf("Quartz points"), titles(purchases, "pend"))
    }

    @Test
    fun `case does not matter in what she types or in the purchase`() {
        val purchases = listOf(purchase("AMETHYST clusters"), purchase("Quartz points"))

        assertEquals(listOf("AMETHYST clusters"), titles(purchases, "aMeTh"))
    }

    @Test
    fun `the words she types can each match in a different field`() {
        val purchases = listOf(
            purchase("Quartz points", supplier = "eBay", notes = "Brazil seller", madeFrom = listOf("Quartz pendant")),
            purchase("Quartz tumbles", supplier = "eBay", notes = "Madagascar"),
        )

        assertEquals(listOf("Quartz points"), titles(purchases, "poi ebay braz pend"))
    }

    @Test
    fun `a word that matches nowhere leaves the purchase out even when the others match`() {
        val purchases = listOf(purchase("Quartz points", supplier = "eBay"))

        assertEquals(emptyList<String>(), titles(purchases, "quartz ebay citrine"))
    }

    @Test
    fun `punctuation and symbols separate words, in what she types and in the purchase`() {
        val purchases = listOf(
            purchase("Rose-quartz hearts, 30pcs!", notes = "Paid via PayPal (order #88)"),
            purchase("Quartz points"),
        )

        assertEquals(listOf("Rose-quartz hearts, 30pcs!"), titles(purchases, "\"quartz,\" #30PC"))
        assertEquals(listOf("Rose-quartz hearts, 30pcs!"), titles(purchases, "88"))
        assertEquals(listOf("Rose-quartz hearts, 30pcs!"), titles(purchases, "ROSE-QUA"))
    }

    @Test
    fun `a word has to start a word, not sit in the middle of one`() {
        val purchases = listOf(purchase("Amethyst clusters"))

        assertEquals(emptyList<String>(), titles(purchases, "thyst"))
    }

    @Test
    fun `a blank search finds every purchase`() {
        val purchases = listOf(purchase("Amethyst clusters"), purchase("Quartz points"))

        assertEquals(listOf("Amethyst clusters", "Quartz points"), titles(purchases, ""))
        assertEquals(listOf("Amethyst clusters", "Quartz points"), titles(purchases, "   "))
        assertEquals(listOf("Amethyst clusters", "Quartz points"), titles(purchases, " - , "))
    }

    @Test
    fun `the purchases found stay newest first`() {
        val newestFirst = listOf(
            purchase("Quartz points, December"),
            purchase("Citrine, November"),
            purchase("Quartz tumbles, October"),
            purchase("Quartz hearts, September"),
        )

        assertEquals(
            listOf("Quartz points, December", "Quartz tumbles, October", "Quartz hearts, September"),
            titles(newestFirst, "quartz"),
        )
    }

    @Test
    fun `search words are runs of letters and digits, lowercase, split on everything else`() {
        assertEquals(listOf("rose", "quartz", "30pcs", "café", "5"), searchWords("  Rose-quartz,  30pcs! CAFÉ_№5 "))
    }

    @Test
    fun `text with no letters or digits has no search words`() {
        assertEquals(emptyList<String>(), searchWords(" -—, ✕ "))
    }

    /** A year of purchases, one a day, as Money reads them: none searched yet. */
    private fun aYearOfPurchases() = (1..365).map { day ->
        purchase(
            if (day % 5 == 0) "Quartz points $day" else "Amethyst clusters $day",
            supplier = listOf("Alibaba", "eBay", "Other")[day % 3],
            notes = "Order $day from the ${if (day % 2 == 0) "Brazil" else "Uruguay"} seller.\nTwo arrived chipped; refunded.",
            madeFrom = listOf("Clear quartz point $day", "Amethyst pendant $day", "Tumbled stone $day"),
        )
    }

    @Test
    fun `the first search of a year of purchases, one a day, has no visible lag`() {
        repeat(3) { aYearOfPurchases().matching("quartz brazil pend") } // warm up the JVM, on other purchases

        // Each time on purchases not searched before, as right after Money reads them: the slowest search there is.
        val slowest = (1..5).maxOf { val year = aYearOfPurchases(); measureTimeMillis { year.matching("qua braz pend eb") } }

        assertEquals(365, aYearOfPurchases().matching("pend").size)
        assertEquals(73, aYearOfPurchases().matching("quartz points").size)
        assertTrue(slowest < 50, "Slowest search took $slowest ms")
    }

    @Test
    fun `the message for a search that finds nothing says what she typed`() {
        assertEquals("No purchases match “rose quartz”", noPurchasesMatch("  rose quartz "))
    }
}
