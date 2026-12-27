package com.crystallistings.app

import com.crystallistings.domain.Gallery
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The phone's gallery, kept in memory. [full] fails every copy as a full phone does, [stuck] every removal; [hold]
 * makes a copy wait until [release].
 */
class FakeGallery : Gallery {
    /** The folder and file contents copied for each listing, by its id. */
    val albums: MutableMap<String, Pair<String, List<List<Byte>>>> = ConcurrentHashMap()
    @Volatile var full = false
    @Volatile var stuck = false
    @Volatile private var gate: CountDownLatch? = null

    fun hold() {
        gate = CountDownLatch(1)
    }

    fun release() {
        gate?.countDown()
    }

    override fun has(id: String) = id in albums

    override fun copy(id: String, folder: String, files: List<File>) {
        gate?.await(5, TimeUnit.SECONDS)
        if (has(id)) return
        if (full) throw IOException("No space left on device")
        albums[id] = folder to files.map { it.readBytes().toList() }
    }

    override fun remove(id: String) {
        if (stuck) throw IOException("Couldn't delete every copy")
        albums.remove(id)
    }
}
