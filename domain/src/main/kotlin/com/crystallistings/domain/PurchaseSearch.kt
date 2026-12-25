package com.crystallistings.domain

/**
 * The purchases that [search] finds, in the order given: those with every word of [search] starting a word of their
 * title, supplier, notes or the titles of the listings made from them, case ignored; each word can be in a different
 * one. A search with no words finds every purchase.
 */
fun List<PurchaseSummary>.matching(search: String): List<PurchaseSummary> {
    val wanted = searchWords(search)
    return filter { purchase -> wanted.all { word -> purchase.searchedWords.any { it.startsWith(word) } } }
}

/** What Money says in place of its list when [search] finds no purchase. */
fun noPurchasesMatch(search: String): String = "No purchases match “${search.trim()}”"
