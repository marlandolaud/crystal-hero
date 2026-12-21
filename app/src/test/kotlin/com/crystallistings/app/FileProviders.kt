package com.crystallistings.app

import androidx.core.content.FileProvider

/**
 * Forgets the FileProvider roots read so far. FileProvider keeps them in a static for the life of the process,
 * but Robolectric gives every test a new data directory, so a root kept from an earlier test is wrong.
 */
fun forgetFileProviderRoots() {
    val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
    synchronized(cache.get(null)!!) { (cache.get(null) as MutableMap<*, *>).clear() }
}
