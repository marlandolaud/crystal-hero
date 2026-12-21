package com.crystallistings.smb

import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.ShareRefused
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName
import java.net.ServerSocket

/** Integration: Test connection against a real Samba server, run in Docker. */
@Testcontainers
class JcifsShareTest {

    companion object {
        private const val SMB_PORT = 445

        /**
         * One share, "media", that only "crystal" (password "secret") can use, with a Crystals folder in it.
         * "visitor" (password "guestpass") can log in to the server but isn't allowed on the share.
         */
        @Container
        @JvmStatic
        val samba: GenericContainer<*> = GenericContainer(DockerImageName.parse("dperson/samba:latest"))
            .withCommand("-u", "crystal;secret", "-u", "visitor;guestpass", "-s", "media;/media;yes;no;no;crystal", "-p")
            .withExposedPorts(SMB_PORT)
            .waitingFor(Wait.forListeningPort())

        @BeforeAll
        @JvmStatic
        fun makeFolder() {
            samba.execInContainer("mkdir", "-p", "/media/Crystals/2026")
        }
    }

    private val share = JcifsShare()

    private fun settings() = SambaSettings(
        server = "${samba.host}:${samba.getMappedPort(SMB_PORT)}",
        share = "media",
        folder = "Crystals",
        username = "crystal",
        password = "secret",
    )

    @Test
    fun `the right settings connect`() {
        assertEquals(ConnectionResult.Connected, share.test(settings()))
    }

    @Test
    fun `a folder inside a folder connects`() {
        assertEquals(ConnectionResult.Connected, share.test(settings().copy(folder = "Crystals/2026")))
    }

    @Test
    fun `no folder means the top of the share`() {
        assertEquals(ConnectionResult.Connected, share.test(settings().copy(folder = "")))
    }

    @Test
    fun `a wrong password is reported as one`() {
        assertEquals(ConnectionResult.WrongPassword, share.test(settings().copy(password = "wrong")))
    }

    @Test
    fun `an unknown username is reported as a wrong password`() {
        assertEquals(ConnectionResult.WrongPassword, share.test(settings().copy(username = "nobody")))
    }

    @Test
    fun `a user who isn't allowed on the share is told so, not that the password is wrong`() {
        assertEquals(
            ConnectionResult.NotAllowed,
            share.test(settings().copy(username = "visitor", password = "guestpass")),
        )
    }

    @Test
    fun `sending as a user who isn't allowed on the share is refused, saying so`() {
        val files = share.files(settings().copy(username = "visitor", password = "guestpass"))

        val refused = assertThrows<ShareRefused> { files.makeFolders("2026") }

        assertEquals("This username isn't allowed on that share", refused.reason)
    }

    @Test
    fun `a share the server doesn't have is reported as not found`() {
        assertEquals(ConnectionResult.ShareNotFound, share.test(settings().copy(share = "photos")))
    }

    @Test
    fun `a folder the share doesn't have is reported as not found`() {
        assertEquals(ConnectionResult.FolderNotFound, share.test(settings().copy(folder = "Gemstones")))
    }

    @Test
    fun `a server name that doesn't exist is reported as server not found`() {
        assertEquals(ConnectionResult.ServerNotFound, share.test(settings().copy(server = "no-such-server.invalid")))
    }

    @Test
    fun `a machine with no Samba server on it is reported as server not found`() {
        val unused = ServerSocket(0).use { it.localPort }

        assertEquals(ConnectionResult.ServerNotFound, share.test(settings().copy(server = "127.0.0.1:$unused")))
    }
}
