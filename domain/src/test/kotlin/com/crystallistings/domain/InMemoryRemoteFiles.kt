package com.crystallistings.domain

import java.io.InputStream
import java.io.OutputStream

/**
 * Test stand-in for the share: files and folders kept in memory, with every call recorded in [calls].
 * [unreachable] makes every call fail as a server that can't be found does; [shortWrites] makes writes
 * to those paths keep one byte too few, as a dropped connection might.
 */
class InMemoryRemoteFiles : RemoteFiles {
    val files = linkedMapOf<String, ByteArray>()
    val folders = mutableSetOf<String>()
    val calls = mutableListOf<String>()
    var unreachable = false
    val shortWrites = mutableSetOf<String>()

    /** Reads of these paths come back one byte short, as a dropped connection might leave them. */
    val shortReads = mutableSetOf<String>()

    /** Fails the read of this path after the first byte, as a dropped connection would. */
    var failReadOf: String? = null

    /** Fails the write to this path after the first bytes, as when the app is killed mid-upload. */
    var failWriteTo: String? = null

    fun text(path: String) = files.getValue(path).decodeToString()

    private fun call(what: String) {
        if (unreachable) throw ShareUnreachable("Server not found")
        calls += what
    }

    override fun makeFolders(path: String) {
        call("makeFolders $path")
        var folder = ""
        for (part in path.split('/')) {
            folder = if (folder.isEmpty()) part else "$folder/$part"
            folders += folder
        }
    }

    override fun write(path: String, from: InputStream) {
        call("write $path")
        check(path.substringBeforeLast('/', "") in folders || '/' !in path) { "No folder for $path" }
        val bytes = from.readBytes()
        if (path == failWriteTo) {
            files[path] = bytes.copyOf(1)
            throw java.io.IOException("Connection reset")
        }
        files[path] = if (path in shortWrites) bytes.copyOf(bytes.size - 1) else bytes
    }

    override fun read(path: String, into: OutputStream) {
        call("read $path")
        val bytes = checkNotNull(files[path]) { "No file $path" }
        if (path == failReadOf) {
            into.write(bytes, 0, 1)
            throw java.io.IOException("Connection reset")
        }
        into.write(if (path in shortReads) bytes.copyOf(bytes.size - 1) else bytes)
    }

    override fun size(path: String): Long? {
        call("size $path")
        return files[path]?.size?.toLong()
    }

    override fun rename(from: String, to: String) {
        call("rename $from $to")
        files[to] = checkNotNull(files.remove(from)) { "No file $from" }
    }

    override fun delete(path: String) {
        call("delete $path")
        files.remove(path)
    }

    override fun folders(path: String): List<String> {
        call("folders $path")
        val prefix = if (path.isEmpty()) "" else "$path/"
        val below = (files.keys + folders).filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        return below.filter { '/' in it }.map { it.substringBefore('/') }.distinct()
    }
}
