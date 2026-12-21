package com.crystallistings.domain

import java.io.InputStream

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
}
