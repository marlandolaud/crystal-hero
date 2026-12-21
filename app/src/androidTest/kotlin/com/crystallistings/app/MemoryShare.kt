package com.crystallistings.app

import com.crystallistings.domain.RemoteFiles
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

/** The share, kept in memory, for device tests. */
class MemoryShare : RemoteFiles {
    val files = ConcurrentHashMap<String, ByteArray>()

    override fun makeFolders(path: String) = Unit

    override fun write(path: String, from: InputStream) {
        files[path] = from.readBytes()
    }

    override fun read(path: String, into: OutputStream) = into.write(checkNotNull(files[path]) { "No file $path" })

    override fun size(path: String): Long? = files[path]?.size?.toLong()

    override fun rename(from: String, to: String) {
        files[to] = checkNotNull(files.remove(from))
    }

    override fun delete(path: String) {
        files.remove(path)
    }

    override fun folders(path: String): List<String> {
        val prefix = if (path.isEmpty()) "" else "$path/"
        val below = files.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        return below.filter { '/' in it }.map { it.substringBefore('/') }.distinct()
    }
}
