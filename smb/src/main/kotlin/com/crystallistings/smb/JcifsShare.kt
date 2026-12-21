package com.crystallistings.smb

import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.RemoteFiles
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SambaShare
import com.crystallistings.domain.ShareRefused
import com.crystallistings.domain.ShareUnreachable
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtStatus
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Properties

/** The home Samba share, reached over SMB2/3 with jcifs-ng. SMB encryption isn't used. */
class JcifsShare : SambaShare {

    override fun test(settings: SambaSettings): ConnectionResult = try {
        // A share the server doesn't have throws; a folder the share doesn't have just isn't there.
        val found = SmbFile(folderUrl(settings), context(settings)).use { it.exists() }
        if (found) ConnectionResult.Connected else ConnectionResult.FolderNotFound
    } catch (e: SmbAuthException) {
        refusal(e)
    } catch (e: SmbException) {
        resultOf(e)
    }

    private fun resultOf(e: SmbException): ConnectionResult = when {
        e.ntStatus == NtStatus.NT_STATUS_BAD_NETWORK_NAME -> ConnectionResult.ShareNotFound
        e.unreachable() -> ConnectionResult.ServerNotFound
        else -> ConnectionResult.Failed(e.message)
    }

    /** The files in the folder set in [settings], on its share, to send listings into. */
    fun files(settings: SambaSettings): RemoteFiles {
        val tidy = settings.tidied()
        return JcifsFiles(folderUrl(tidy), context(tidy))
    }

    private class JcifsFiles(private val folder: String, private val context: CIFSContext) : RemoteFiles {
        override fun makeFolders(path: String) = on("$path/") { if (!it.exists()) it.mkdirs() }

        override fun write(path: String, from: InputStream) = on(path) { file ->
            file.openOutputStream(false).use { from.copyTo(it) }
            Unit
        }

        override fun read(path: String, into: OutputStream) = on(path) { file ->
            file.openInputStream().use { it.copyTo(into) }
            Unit
        }

        override fun size(path: String): Long? = on(path) { if (it.exists()) it.length() else null }

        override fun rename(from: String, to: String) = on(from) { file ->
            SmbFile(folder + to, context).use { file.renameTo(it, true) }
        }

        override fun delete(path: String) = on(path) { if (it.exists()) it.delete() }

        override fun folders(path: String): List<String> = on(if (path.isEmpty()) "" else "$path/") { folder ->
            if (!folder.exists()) return@on emptyList()
            // A folder's name comes with a trailing slash (2026/).
            folder.listFiles().mapNotNull { child -> child.use { if (it.isDirectory) it.name.trimEnd('/') else null } }
        }

        /**
         * Runs [action] on the file at [path]; a server that can't be reached throws [ShareUnreachable], and one
         * that turns the login away throws [ShareRefused].
         */
        private fun <T> on(path: String, action: (SmbFile) -> T): T = try {
            SmbFile(folder + path, context).use(action)
        } catch (e: SmbAuthException) {
            throw ShareRefused(refusal(e).message, e)
        } catch (e: SmbException) {
            throw if (e.unreachable()) ShareUnreachable(e.message, e) else e
        }
    }

    /** smb://server/share/folder/, or the top of the share when there is no folder. */
    private fun folderUrl(settings: SambaSettings): String {
        val folder = if (settings.folder.isEmpty()) "" else "${settings.folder}/"
        return "smb://${settings.server}/${settings.share}/$folder"
    }

    private fun context(settings: SambaSettings): CIFSContext {
        val properties = Properties().apply {
            // DNS first, then a NetBIOS broadcast: home servers are often known only by a name like NAS.
            setProperty("jcifs.resolveOrder", "DNS,BCAST")
            setProperty("jcifs.smb.client.minVersion", "SMB202")
            setProperty("jcifs.smb.client.maxVersion", "SMB311")
            // A test that hangs is worse than one that says the server wasn't found.
            setProperty("jcifs.smb.client.connTimeout", TIMEOUT_MILLIS)
            setProperty("jcifs.smb.client.responseTimeout", TIMEOUT_MILLIS)
            setProperty("jcifs.smb.client.soTimeout", TIMEOUT_MILLIS)
        }
        return BaseContext(PropertyConfiguration(properties))
            .withCredentials(NtlmPasswordAuthenticator(null, settings.username, settings.password))
    }

    private companion object {
        const val TIMEOUT_MILLIS = "10000"
    }
}

/** Why the server turned the login away: logged in but not let into the share, or the login itself failing. */
private fun refusal(e: SmbAuthException): ConnectionResult =
    if (e.ntStatus == NtStatus.NT_STATUS_ACCESS_DENIED) ConnectionResult.NotAllowed else ConnectionResult.WrongPassword

/** Whether this failure is the server not being reached at all, rather than it saying no. */
private fun Throwable.unreachable(): Boolean = generateSequence(this) { it.cause }.any {
    it is UnknownHostException || it is ConnectException || it is NoRouteToHostException || it is SocketTimeoutException
}
