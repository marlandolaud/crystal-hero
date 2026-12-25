package com.crystallistings.domain

/**
 * The words of [text] as search sees them: runs of letters and digits, lowercase, split on everything else, so
 * punctuation and symbols are never part of a word ("Rose-quartz, 30pcs!" is rose, quartz, 30pcs).
 */
fun searchWords(text: String): List<String> = text.lowercase().split(notWordCharacters).filter { it.isNotEmpty() }

private val notWordCharacters = Regex("[^\\p{L}\\p{N}]+")
