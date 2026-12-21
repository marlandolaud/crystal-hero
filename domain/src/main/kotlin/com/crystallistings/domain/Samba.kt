package com.crystallistings.domain

/** Where listings are sent: a folder on a share on the home Samba server, and who to log in as. */
data class SambaSettings(
    val server: String = "",
    val share: String = "",
    val folder: String = "Crystals",
    val username: String = "",
    val password: String = "",
) {
    /** These settings with stray spaces and slashes taken off; the password is kept exactly as typed. */
    fun tidied(): SambaSettings = copy(
        server = server.trim(),
        share = share.trimPath(),
        folder = folder.trimPath(),
        username = username.trim(),
    )

    private fun String.trimPath() = replace('\\', '/').trim().trim('/').trim()
}

/** What Test connection found, said in plain words. */
sealed class ConnectionResult(val message: String) {
    /** Whether the share and folder were reached with these settings. */
    val connected get() = this == Connected

    data object Connected : ConnectionResult("Connected")
    data object WrongPassword : ConnectionResult("Wrong username or password")
    data object ServerNotFound : ConnectionResult("Server not found. Check the name and that you're on home Wi-Fi")
    data object ShareNotFound : ConnectionResult("Share not found on the server")
    data object FolderNotFound : ConnectionResult("Folder not found on the share")

    /** The login worked, but this username can't open the share. */
    data object NotAllowed : ConnectionResult("This username isn't allowed on that share")

    /** A setting the share can't be tried without is blank. */
    data class Missing(val setting: String) : ConnectionResult("Enter the $setting")

    /** Anything else that went wrong, with the reason if there is one. */
    data class Failed(val reason: String?) :
        ConnectionResult(if (reason == null) "Couldn't connect" else "Couldn't connect: $reason")
}

/** The Samba share, as Test connection sees it. */
fun interface SambaShare {
    /** Logs in with [settings] and looks for the share and folder. Blocks while it does. */
    fun test(settings: SambaSettings): ConnectionResult
}

/** Tries [settings] on [share], once the settings it needs are filled in. */
fun checkConnection(settings: SambaSettings, share: SambaShare): ConnectionResult {
    val tidy = settings.tidied()
    return when {
        tidy.server.isEmpty() -> ConnectionResult.Missing("server")
        tidy.share.isEmpty() -> ConnectionResult.Missing("share")
        else -> share.test(tidy)
    }
}
