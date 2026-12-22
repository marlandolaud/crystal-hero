package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class PurchaseFormTest {

    private val good = PurchaseForm(
        name = "Quartz points",
        date = "2026-11-28",
        supplier = Supplier.Alibaba,
        itemCost = "180",
        shipping = "35.50",
        duties = "12.25",
        salesTax = "12.25",
        pieces = "30",
    )

    @Test
    fun `a complete form has no errors`() {
        assertEquals(PurchaseErrors(), checkPurchase(good).second)
    }

    @Test
    fun `item cost is needed`() {
        assertEquals("Enter what the pieces cost, like 180 or 180.50", checkPurchase(good.copy(itemCost = " ")).second.itemCost)
    }

    @Test
    fun `shipping, duties and sales tax may be left blank and count as nothing`() {
        val (checked, errors) = checkPurchase(good.copy(shipping = "", duties = " ", salesTax = ""))

        assertEquals(PurchaseErrors(), errors)
        assertEquals(BigDecimal.ZERO, checked!!.shipping)
        assertEquals(BigDecimal.ZERO, checked.duties)
        assertEquals(BigDecimal.ZERO, checked.salesTax)
    }

    @Test
    fun `amounts must be plain money, a dollar sign allowed`() {
        val (checked, errors) = checkPurchase(good.copy(itemCost = "$180.5", shipping = "3.555", duties = "abc", salesTax = "-1"))

        assertNull(checked)
        assertEquals(
            PurchaseErrors(
                shipping = "Enter an amount like 12 or 12.50",
                duties = "Enter an amount like 12 or 12.50",
                salesTax = "Enter an amount like 12 or 12.50",
            ),
            errors,
        )
        assertEquals(BigDecimal("180.5"), checkPurchase(good.copy(itemCost = " $180.5 ")).first!!.itemCost)
    }

    @Test
    fun `pieces must be a whole number of at least one`() {
        val error = "Enter how many pieces, like 30"
        assertEquals(error, checkPurchase(good.copy(pieces = "")).second.pieces)
        assertEquals(error, checkPurchase(good.copy(pieces = "0")).second.pieces)
        assertEquals(error, checkPurchase(good.copy(pieces = "2.5")).second.pieces)
        assertEquals(error, checkPurchase(good.copy(pieces = "99999999999")).second.pieces)
        assertEquals(1, checkPurchase(good.copy(pieces = " 1 ")).first!!.pieces)
    }

    @Test
    fun `the date must be a real day written year first`() {
        val error = "Enter a date like 2026-11-28"
        assertEquals(error, checkPurchase(good.copy(date = "11/28/2026")).second.date)
        assertEquals(error, checkPurchase(good.copy(date = "2026-02-30")).second.date)
        assertEquals(error, checkPurchase(good.copy(date = "")).second.date)
        assertEquals(java.time.LocalDate.of(2026, 11, 28), checkPurchase(good.copy(date = " 2026-11-28 ")).first!!.date)
    }

    @Test
    fun `her cost per piece is optional, and must be an amount when given`() {
        assertNull(checkPurchase(good).first!!.costPerPieceOverride)
        assertEquals(BigDecimal("12.00"), checkPurchase(good.copy(costPerPiece = "12.00")).first!!.costPerPieceOverride)
        assertEquals("Enter an amount like 12 or 12.50", checkPurchase(good.copy(costPerPiece = "twelve")).second.costPerPiece)
    }

    @Test
    fun `name and notes are kept trimmed`() {
        val checked = checkPurchase(good.copy(name = "  Quartz points ", notes = " Order 1234\n")).first!!

        assertEquals("Quartz points", checked.name)
        assertEquals("Order 1234", checked.notes)
    }

    @Test
    fun `while she types, the form shows the total and the even split`() {
        assertEquals(PurchaseFigures(total = "$240.00", evenSplit = "$8.00"), purchaseFigures(good))
    }

    @Test
    fun `the total shows once the costs are amounts, the split once pieces are too`() {
        assertEquals(PurchaseFigures(total = "$180.00", evenSplit = null), purchaseFigures(good.copy(shipping = "", duties = "", salesTax = "", pieces = "")))
        assertEquals(PurchaseFigures(total = null, evenSplit = null), purchaseFigures(good.copy(shipping = "x")))
        assertEquals(PurchaseFigures(total = null, evenSplit = null), purchaseFigures(good.copy(itemCost = "")))
    }

    @Test
    fun `money is shown in dollars with thousands separators`() {
        assertEquals("$1,284.50", dollars(BigDecimal("1284.5")))
        assertEquals("$0.00", dollars(BigDecimal.ZERO))
    }
}
