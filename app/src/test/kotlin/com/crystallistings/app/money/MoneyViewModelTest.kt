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
    fun aSavedPurchaseIsQueuedForTheShareAndOneThatFailsItsChecksIsNot() = runBlocking {
        val purchases = Purchases(folder.root, Clock.systemUTC())
        val queued = mutableListOf<String>()
        val money = MoneyViewModel(
            purchases,
            receiptFrom = { error("No receipt in this test") },
            sendPurchase = { queued += it; true },
            io = Dispatchers.Unconfined,
        )

        money.add(form.copy(pieces = "0"), null)
        assertEquals(emptyList<String>(), queued)

        money.add(form, null)
        assertEquals(listOf(purchases.all().single().id), queued)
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

    private fun reporting(make: (Int) -> List<java.io.File>, send: (Int) -> Boolean = { true }) = MoneyViewModel(
        Purchases(folder.root, Clock.systemUTC()),
        receiptFrom = { error("No receipt in this test") },
        makeReport = make,
        sendReport = send,
        io = Dispatchers.Unconfined,
    )

    @Test
    fun noReportHasBeenAskedForToStartWith() {
        assertEquals(ReportState.None, reporting(make = { error("not made") }).report.value)
    }

    @Test
    fun aReportIsMakingWhileItIsMade() = runBlocking {
        lateinit var money: MoneyViewModel
        var whileMade: ReportState? = null
        money = reporting(make = { whileMade = money.report.value; emptyList() })

        money.yearEndReport(2026)

        assertEquals(ReportState.Making, whileMade)
    }

    @Test
    fun aMadeReportIsReturnedAndQueuedForTheShareForThatYear() = runBlocking {
        val made = listOf(java.io.File("a.csv"), java.io.File("a.pdf"))
        val queued = mutableListOf<Int>()
        val money = reporting(make = { made }, send = { queued += it; true })

        assertEquals(made, money.yearEndReport(2025))
        assertEquals(listOf(2025), queued)
        assertEquals(ReportState.Done("Saved on the phone. A copy goes to the share, in Reports/2025."), money.report.value)
    }

    @Test
    fun withNoShareSetUpItSaysHowToKeepACopy() = runBlocking {
        val money = reporting(make = { emptyList() }, send = { false })

        money.yearEndReport(2026)

        assertEquals(ReportState.Done("Saved on the phone. Set up the share in Settings to keep a copy there."), money.report.value)
    }

    @Test
    fun aReportThatCantBeWrittenSaysWhyAndIsntSent() = runBlocking {
        var sent = false
        val money = reporting(make = { throw java.io.IOException("No space left on device") }, send = { sent = true; true })

        assertNull(money.yearEndReport(2026))
        assertEquals(ReportState.Done("Couldn't make the report: No space left on device"), money.report.value)
        assertEquals(false, sent)
    }

    @Test
    fun aFailureWithNoReasonStillSaysSomething() = runBlocking {
        val money = reporting(make = { throw java.io.IOException() })

        money.yearEndReport(2026)

        assertEquals(ReportState.Done("Couldn't make the report: the phone's storage failed"), money.report.value)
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
