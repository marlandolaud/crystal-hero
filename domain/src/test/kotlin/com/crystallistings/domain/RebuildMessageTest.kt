package com.crystallistings.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException

/** What Rebuild from share tells her, in plain words. */
class RebuildMessageTest {

    @Test
    fun `listings added are counted`() {
        assertEquals("Added 3 listings from the share", rebuildMessage(RebuildResult(added = 3, incomplete = 0)))
        assertEquals("Added 1 listing from the share", rebuildMessage(RebuildResult(added = 1, incomplete = 0)))
    }

    @Test
    fun `nothing added says so`() {
        assertEquals("No new listings on the share", rebuildMessage(RebuildResult(added = 0, incomplete = 0)))
    }

    @Test
    fun `incomplete folders skipped are counted after`() {
        assertEquals(
            "Added 2 listings from the share · Skipped 1 incomplete folder",
            rebuildMessage(RebuildResult(added = 2, incomplete = 1)),
        )
        assertEquals(
            "No new listings on the share · Skipped 4 incomplete folders",
            rebuildMessage(RebuildResult(added = 0, incomplete = 4)),
        )
    }

    @Test
    fun `purchases brought back are counted with the listings`() {
        assertEquals(
            "Added 3 listings and 2 purchases from the share",
            rebuildMessage(RebuildResult(added = 3, incomplete = 0, purchases = 2)),
        )
        assertEquals(
            "Added 1 listing and 1 purchase from the share",
            rebuildMessage(RebuildResult(added = 1, incomplete = 0, purchases = 1)),
        )
    }

    @Test
    fun `purchases brought back without listings are counted alone`() {
        assertEquals(
            "Added 2 purchases from the share · Skipped 1 incomplete folder",
            rebuildMessage(RebuildResult(added = 0, incomplete = 1, purchases = 2)),
        )
        assertEquals("Added 1 purchase from the share", rebuildMessage(RebuildResult(added = 0, incomplete = 0, purchases = 1)))
    }

    @Test
    fun `a share that can't be reached says to check the Wi-Fi`() {
        assertEquals(
            "Couldn't reach the share. Check you're on home Wi-Fi, then try again.",
            whyNoRebuild(ShareUnreachable("Server not found")),
        )
    }

    @Test
    fun `a refused login says why`() {
        assertEquals("Couldn't rebuild: Wrong username or password", whyNoRebuild(ShareRefused("Wrong username or password")))
    }

    @Test
    fun `any other failure gives its reason when there is one`() {
        assertEquals("Couldn't rebuild: Connection reset", whyNoRebuild(IOException("Connection reset")))
        assertEquals("Couldn't rebuild from the share", whyNoRebuild(IOException()))
    }
}
