package com.crystallistings.app.money

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.moneyTotals
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.Purchases
import com.crystallistings.domain.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.Clock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import android.os.Looper
import kotlinx.coroutines.asCoroutineDispatcher
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.ZoneOffset

/** Integration: the Money view model over purchases kept in a real (temporary) folder. */
@RunWith(AndroidJUnit4::class)
class MoneyViewModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val form = PurchaseForm(date = "2026-11-28", itemCost = "180", pieces = "30")

    @Test
    fun aReceiptAndroidNoLongerLetsTheAppReadIsSaidRatherThanCrashing() = runBlocking {
        // After Android restores the app, the picker's permission to read what she picked is gone.
        val purchases = Purchases(folder.root, Clock.systemUTC())
        val money = MoneyViewModel(
            purchases,
            receiptFrom = { Receipt("jpg") { throw SecurityException("No permission to read $it") } },
            io = Dispatchers.Unconfined,
        )

        val result = money.add(form, Uri.parse("content://media/picker/0/1"))

        assertNull(result)
        assertEquals(emptyList<Any>(), purchases.all())
    }

    @Test
    fun theTotalsStartOnTheNewestYearAndSwitchToTheYearShePicks() = runBlocking {
        val money = MoneyViewModel(
            Purchases(folder.root, Clock.systemUTC()),
            receiptFrom = { error("No receipt in this test") },
            years = { listOf(2026, 2025) },
            totals = { year -> totalsFor(year) },
            io = Dispatchers.Unconfined,
        )

        assertEquals(MoneyYear(2026, listOf(2026, 2025), totalsFor(2026)), money.year.value)

        money.pickYear(2025)

        assertEquals(MoneyYear(2025, listOf(2026, 2025), totalsFor(2025)), money.year.value)
    }

    @Test
    fun withNoTotalsToShowThereIsNoYear() {
        val money = MoneyViewModel(
            Purchases(folder.root, Clock.systemUTC()),
            receiptFrom = { error("No receipt in this test") },
            io = Dispatchers.Unconfined,
        )

        assertNull(money.year.value)
    }

    @Test
    fun aYearPickedAfterAnotherWinsEvenIfTheFirstIsSlowerToRead() {
        val slow = CountDownLatch(1)
        val io = Executors.newCachedThreadPool().asCoroutineDispatcher()
        val money = MoneyViewModel(
            Purchases(folder.root, Clock.systemUTC()),
            receiptFrom = { error("No receipt in this test") },
            years = { listOf(2026, 2025, 2024) },
            totals = { year ->
                if (year == 2025) slow.await()
                totalsFor(year)
            },
            io = io,
        )
        waitUntil { money.year.value?.year == 2026 }

        money.pickYear(2025)
        money.pickYear(2024)
        waitUntil { money.year.value?.year == 2024 }
        slow.countDown()
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(2024, money.year.value?.year)
        io.close()
    }

    private fun waitUntil(done: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        error("Timed out")
    }

    private fun totalsFor(year: Int) = moneyTotals(emptyList(), year, LocalDate.parse("2026-12-22"), ZoneOffset.UTC)
}
