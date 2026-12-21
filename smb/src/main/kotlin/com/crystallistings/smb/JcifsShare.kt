package com.crystallistings.smb

import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SambaShare
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtStatus
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Properties

/** The home Samba share, reached over SMB2/3 with jcifs-ng. SMB encryption isn't used. */
class JcifsShare : SambaShare {

    override fun test(settings: SambaSettings): ConnectionResult = try {
        // A share the server doesn't have throws; a folder the share doesn't have just isn't there.
        val folder = if (settings.folder.isEmpty()) "" else "${settings.folder}/"
        val found = SmbFile("smb://${settings.server}/${settings.share}/$folder", context(settings)).use { it.exists() }
        if (found) ConnectionResult.Connected else ConnectionResult.FolderNotFound
    } catch (e: SmbAuthException) {
        // Logged in, but turned away at the share; anything else is the login itself failing.
        if (e.ntStatus == NtStatus.NT_STATUS_ACCESS_DENIED) ConnectionResult.NotAllowed else ConnectionResult.WrongPassword
    } catch (e: SmbException) {
        resultOf(e)
    }

    private fun resultOf(e: SmbException): ConnectionResult = when {
        e.ntStatus == NtStatus.NT_STATUS_BAD_NETWORK_NAME -> ConnectionResult.ShareNotFound
        e.causes().any { it is UnknownHostException || it is ConnectException || it is NoRouteToHostException || it is SocketTimeoutException } ->
            ConnectionResult.ServerNotFound
        else -> ConnectionResult.Failed(e.message)
    }

    private fun Throwable.causes() = generateSequence(this) { it.cause }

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
