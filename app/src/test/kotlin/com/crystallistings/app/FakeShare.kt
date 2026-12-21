package com.crystallistings.app

import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SambaShare
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A Samba share that answers [result] and records the settings it was tried with. Can be held mid-test. */
class FakeShare : SambaShare {
    @Volatile var result: ConnectionResult = ConnectionResult.Connected
    val tested: MutableList<SambaSettings> = Collections.synchronizedList(mutableListOf())
    @Volatile private var gate: CountDownLatch? = null

    /** Tests wait, as on a slow network, until [release]. */
    fun hold() {
        gate = CountDownLatch(1)
    }

    fun release() {
        gate?.countDown()
    }

    override fun test(settings: SambaSettings): ConnectionResult {
        tested += settings
        gate?.await(5, TimeUnit.SECONDS)
        return result
    }
}
