package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException

class AfterFailedSendTest {

    @Test
    fun `a server out of reach is waited for, however many times it has failed`() {
        assertEquals(AfterFailure.Retry, afterFailedSend(ShareUnreachable("Server not found"), tries = 50))
    }

    @Test
    fun `a login the share turns away stops at once with its reason`() {
        assertEquals(
            AfterFailure.Stop("Wrong username or password"),
            afterFailedSend(ShareRefused("Wrong username or password"), tries = 1),
        )
    }

    @Test
    fun `a size mismatch is tried again, twice`() {
        val mismatch = UploadCheckFailed("01.jpg is 3 bytes on the share, not 8")

        assertEquals(AfterFailure.Retry, afterFailedSend(mismatch, tries = 1))
        assertEquals(AfterFailure.Retry, afterFailedSend(mismatch, tries = 2))
    }

    @Test
    fun `a size mismatch stops on the third failure with its reason`() {
        val mismatch = UploadCheckFailed("01.jpg is 3 bytes on the share, not 8")

        assertEquals(AfterFailure.Stop("01.jpg is 3 bytes on the share, not 8"), afterFailedSend(mismatch, tries = 3))
    }

    @Test
    fun `any other error stops on the third failure too`() {
        assertEquals(AfterFailure.Retry, afterFailedSend(IOException("Disk full"), tries = 2))
        assertEquals(AfterFailure.Stop("Disk full"), afterFailedSend(IOException("Disk full"), tries = 3))
    }

    @Test
    fun `an error without a message stops without a reason`() {
        assertEquals(AfterFailure.Stop(null), afterFailedSend(IllegalStateException(), tries = 3))
    }
}
