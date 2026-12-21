package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Test connection: what is checked before the share is tried, and how each result is worded. */
class ShareCheckTest {

    private val settings = SambaSettings(
        server = "192.168.1.20",
        share = "media",
        folder = "Crystals",
        username = "crystal",
        password = "secret",
    )

    /** A share that records what it was asked to test and answers [result]. */
    private class RecordingShare(private val result: ConnectionResult = ConnectionResult.Connected) : SambaShare {
        val tested = mutableListOf<SambaSettings>()
        override fun test(settings: SambaSettings): ConnectionResult {
            tested += settings
            return result
        }
    }

    @Test
    fun `complete settings are tried on the share and its answer is the result`() {
        val share = RecordingShare(ConnectionResult.WrongPassword)

        assertEquals(ConnectionResult.WrongPassword, checkConnection(settings, share))
        assertEquals(listOf(settings), share.tested)
    }

    @Test
    fun `without a server the share isn't tried`() {
        val share = RecordingShare()

        assertEquals(ConnectionResult.Missing("server"), checkConnection(settings.copy(server = "  "), share))
        assertEquals(emptyList<SambaSettings>(), share.tested)
    }

    @Test
    fun `without a share name the share isn't tried`() {
        val share = RecordingShare()

        assertEquals(ConnectionResult.Missing("share"), checkConnection(settings.copy(share = ""), share))
        assertEquals(emptyList<SambaSettings>(), share.tested)
    }

    @Test
    fun `a missing setting is named`() {
        assertEquals("share", ConnectionResult.Missing("share").setting)
    }

    @Test
    fun `the server is asked for first when both are missing`() {
        assertEquals(
            ConnectionResult.Missing("server"),
            checkConnection(settings.copy(server = "", share = ""), RecordingShare()),
        )
    }

    @Test
    fun `no username, password or folder is needed to try the share`() {
        val bare = settings.copy(folder = "", username = "", password = "")
        val share = RecordingShare()

        assertEquals(ConnectionResult.Connected, checkConnection(bare, share))
        assertEquals(listOf(bare), share.tested)
    }

    @Test
    fun `stray spaces and slashes are tidied before the share is tried`() {
        val share = RecordingShare()

        checkConnection(
            settings.copy(server = " nas.local ", share = "/media/ ", folder = " /Crystals/2026/ ", username = " crystal "),
            share,
        )

        val tried = share.tested.single()
        assertEquals("nas.local", tried.server)
        assertEquals("media", tried.share)
        assertEquals("Crystals/2026", tried.folder)
        assertEquals("crystal", tried.username)
    }

    @Test
    fun `the password is tried exactly as typed`() {
        val share = RecordingShare()

        checkConnection(settings.copy(password = " pa ss "), share)

        assertEquals(" pa ss ", share.tested.single().password)
    }

    @Test
    fun `backslashes in the folder count as slashes`() {
        assertEquals("Crystals/2026", settings.copy(folder = "\\Crystals\\2026\\").tidied().folder)
    }

    @Test
    fun `each result is said in plain words`() {
        assertEquals("Connected", ConnectionResult.Connected.message)
        assertEquals("Wrong username or password", ConnectionResult.WrongPassword.message)
        assertEquals("Server not found. Check the name and that you're on home Wi-Fi", ConnectionResult.ServerNotFound.message)
        assertEquals("Share not found on the server", ConnectionResult.ShareNotFound.message)
        assertEquals("Folder not found on the share", ConnectionResult.FolderNotFound.message)
        assertEquals("This username isn't allowed on that share", ConnectionResult.NotAllowed.message)
        assertEquals("Enter the server", ConnectionResult.Missing("server").message)
        assertEquals("Couldn't connect: timed out", ConnectionResult.Failed("timed out").message)
    }

    @Test
    fun `only Connected counts as connected`() {
        assertEquals(true, ConnectionResult.Connected.connected)
        assertEquals(false, ConnectionResult.WrongPassword.connected)
        assertEquals(false, ConnectionResult.Missing("share").connected)
    }

    @Test
    fun `new settings are blank, with the folder suggested`() {
        val blank = SambaSettings()

        assertEquals("", blank.server)
        assertEquals("", blank.share)
        assertEquals("Crystals", blank.folder)
        assertEquals("", blank.username)
        assertEquals("", blank.password)
    }

    @Test
    fun `a failure with no reason still says it couldn't connect`() {
        assertEquals("Couldn't connect", ConnectionResult.Failed(null).message)
        assertNull(ConnectionResult.Failed(null).reason)
    }
}
