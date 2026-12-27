package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What the price's copy icon takes: the number alone, for a post's number box. */
class BareAmountTest {

    @Test
    fun `spaces and a dollar sign are left off`() {
        assertEquals("24.50", bareAmount(" $ 24.50 "))
        assertEquals("24", bareAmount("24"))
    }

    @Test
    fun `a dollar sign alone is no amount`() {
        assertEquals("", bareAmount(" $ "))
    }
}
