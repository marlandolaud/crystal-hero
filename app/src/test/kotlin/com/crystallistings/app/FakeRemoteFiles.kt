package com.crystallistings.app

import com.crystallistings.domain.RemoteFiles
import com.crystallistings.domain.ShareRefused
import com.crystallistings.domain.ShareUnreachable
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The share, kept in memory. [unreachable] fails every call as a server that can't be found does, [refused] as
 * one that turns the login away does, and [truncating] cuts every file written short; [holdAfter] makes the
 * upload wait, after that many files have landed, until [release], and [holdReads] every download.
 */
class FakeRemoteFiles : RemoteFiles {
    val files: MutableMap<String, ByteArray> = ConcurrentHashMap()
    @Volatile var unreachable = false
    @Volatile var refused = false
    @Volatile var truncating = false
    @Volatile private var hold: Pair<Int, CountDownLatch>? = null

    /** Every file read comes back one byte short, as a dropped connection might leave it. */
    @Volatile var shortReads = false
    @Volatile private var readHold: CountDownLatch? = null

    /** Makes every read wait until [release]. */
    fun holdReads() {
        readHold = CountDownLatch(1)
    }

    fun holdAfter(files: Int) {
        hold = files to CountDownLatch(1)
    }

    fun release() {
        hold?.second?.countDown()
        readHold?.countDown()
    }

    private fun reach() {
        if (unreachable) throw ShareUnreachable("Server not found")
        if (refused) throw ShareRefused("Wrong username or password")
    }

    override fun makeFolders(path: String) = reach()

    override fun write(path: String, from: InputStream) {
        reach()
        hold?.let { (after, gate) -> if (files.count { !it.key.endsWith("listing.json") } >= after) gate.await(5, TimeUnit.SECONDS) }
        files[path] = from.readBytes().let { if (truncating) it.copyOf(it.size / 2) else it }
    }

    override fun read(path: String, into: OutputStream) {
        reach()
        readHold?.await(5, TimeUnit.SECONDS)
        val bytes = checkNotNull(files[path]) { "No file $path" }
        into.write(if (shortReads) bytes.copyOf(bytes.size - 1) else bytes)
    }

    override fun size(path: String): Long? {
        reach()
        return files[path]?.size?.toLong()
    }

    override fun rename(from: String, to: String) {
        reach()
        files[to] = checkNotNull(files.remove(from))
    }

    override fun delete(path: String) {
        reach()
        files.remove(path)
    }

    override fun folders(path: String): List<String> {
        reach()
        val prefix = if (path.isEmpty()) "" else "$path/"
        val below = files.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        return below.filter { '/' in it }.map { it.substringBefore('/') }.distinct()
    }
}
