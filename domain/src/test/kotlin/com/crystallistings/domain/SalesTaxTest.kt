package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class SalesTaxTest {

    private fun tax(itemCost: String, rate: String) = salesTaxFor(PurchaseForm(itemCost = itemCost), BigDecimal(rate))

    @Test
    fun `the tax is the item cost times the rate, always with two decimals`() {
        assertEquals("14.40", tax("180", "8"))
        assertEquals("8.00", tax("100", "8"))
        assertEquals("0.00", tax("0", "8"))
    }

    @Test
    fun `a rate can have decimals`() {
        assertEquals("16.50", tax("200", "8.25"))
        assertEquals("88.75", tax("1000", "8.875"))
    }

    @Test
    fun `the tax is rounded half up to the cent`() {
        // 0.005 exactly, which rounding to the even cent would lose.
        assertEquals("0.01", tax("0.50", "1"))
        // 0.0049
        assertEquals("0.00", tax("0.49", "1"))
        // 14.89125
        assertEquals("14.89", tax("180.50", "8.25"))
    }

    @Test
    fun `item cost is read as the form reads it`() {
        assertEquals("14.40", tax(" $180 ", "8"))
    }

    @Test
    fun `there is no tax without a valid item cost`() {
        for (itemCost in listOf("", "  ", "abc", "-180", "1.234")) assertNull(tax(itemCost, "8"), itemCost)
    }

    @Test
    fun `shipping and duties are not taxed`() {
        val form = PurchaseForm(itemCost = "180", shipping = "35.50", duties = "not money", salesTax = "99")

        assertEquals("14.40", salesTaxFor(form, BigDecimal("8")))
    }

    @Test
    fun `a rate above 0 and below 100 with up to 4 decimals is accepted`() {
        for (typed in listOf("8", "8.25", "8.875", "0.0001", "8.1234", "99.9999", "10")) {
            assertEquals(BigDecimal(typed), parseSalesTaxRate(typed), typed)
        }
        assertEquals(BigDecimal("8.25"), parseSalesTaxRate(" 8.25 "))
    }

    @Test
    fun `any other rate is refused`() {
        for (typed in listOf("", " ", "0", "0.0000", "100", "100.5", "-1", "abc", "8.12345", "8.", "8,25", "1e1", "8%")) {
            assertNull(parseSalesTaxRate(typed), typed)
        }
    }

    @Test
    fun `a rate is shown without trailing zeros`() {
        assertEquals("8.25", rateText(BigDecimal("8.25")))
        assertEquals("8.875", rateText(BigDecimal("8.875")))
        assertEquals("8.5", rateText(BigDecimal("8.50")))
        assertEquals("8", rateText(BigDecimal("8.0")))
        assertEquals("10", rateText(BigDecimal("10")))
    }
}
