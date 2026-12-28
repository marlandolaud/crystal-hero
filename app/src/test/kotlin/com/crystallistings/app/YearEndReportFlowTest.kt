package com.crystallistings.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.Platform
import com.crystallistings.domain.PurchaseForm
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors

/**
 * Integration: Year-end report on the Money screen, through the real app, folders and WorkManager (its test driver
 * standing in for the network), with the share kept in memory.
 */
@RunWith(AndroidJUnit4::class)
class YearEndReportFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val remote = FakeRemoteFiles()
    private val thisYear = LocalDate.now().year
    private val lastYear = thisYear - 1

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        forgetFileProviderRoots()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.remoteFiles = { remote }
        sell("Quartz point", "8", SaleForm("$thisYear-01-01", Platform.Depop, "24"))
        sell("Agate slice", "10", SaleForm("$lastYear-12-30", Platform.Ebay, "50", fees = "6.50"))
    }

    @After
    fun close() {
        scenario?.close()
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    private fun sell(title: String, cost: String, sale: SaleForm) = onWorkerThread {
        val id = (app.listings.create(ListingForm(title, otherCost = cost)) as SaveResult.Saved).listing.id
        app.listings.markSold(id, sale)
    }

    private fun setUpShare() {
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
    }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodes(hasText(text))[0]
    }

    private fun openMoney() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Bulk purchases")
    }

    /** Picks [year] on Money's year chip, once Money has read the years there are. */
    private fun pickYear(year: Int) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Year: $thisYear")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Year: $thisYear").performClick()
        waitFor("$year").performClick()
    }

    private fun tapYearEndReport() {
        waitFor("Year-end report (CSV + PDF)").performScrollTo().performClick()
    }

    /** The share sheet she was sent to, once it opens. */
    private fun shareSheet(): Intent {
        var started: Intent? = null
        compose.waitUntil(5_000) {
            scenario!!.onActivity { activity: Activity -> started = started ?: shadowOf(activity).nextStartedActivity }
            started != null
        }
        return started!!
    }

    @Suppress("DEPRECATION")
    private fun sharedFiles(chooser: Intent): List<Uri> =
        chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()

    private fun read(uri: Uri) = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    private fun reportFolder(year: Int) = File(app.filesDir, "Reports/$year")

    private fun work(year: Int = thisYear) = WorkManager.getInstance(app).getWorkInfosForUniqueWork("report-$year").get()

    private fun connect(year: Int = thisYear) {
        work(year).forEach { WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(it.id) }
    }

    /** The send once its try is over: a CoroutineWorker carries on after the test driver hands it over. */
    private fun settled(): WorkInfo {
        compose.waitUntil(5_000) { work().single().state != WorkInfo.State.RUNNING }
        return work().single()
    }

    @Test
    fun theReportOffersTheYearsCsvAndPdfThroughTheShareSheet() {
        setUpShare()
        openMoney()

        tapYearEndReport()

        val chooser = shareSheet()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val files = sharedFiles(chooser)
        assertEquals(2, files.size)
        val csv = read(files[0]).decodeToString()
        assertTrue(csv, csv.contains("\r\nSale,$thisYear-01-01,Quartz point,Depop,24.00,"))
        assertTrue(!csv.contains("Agate slice"))
        assertEquals("%PDF", read(files[1]).copyOf(4).decodeToString())
        @Suppress("DEPRECATION")
        val sent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertTrue(sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(2, sent.clipData!!.itemCount)
    }

    @Test
    fun theFilesAreKeptOnThePhoneInTheYearsFolder() {
        openMoney()

        tapYearEndReport()
        shareSheet()

        assertEquals(
            setOf("$thisYear-sales-and-purchases.csv", "$thisYear-summary.pdf"),
            reportFolder(thisYear).list()!!.toSet(),
        )
    }

    @Test
    fun theReportIsForTheYearSheHasPicked() {
        openMoney()
        pickYear(lastYear)
        waitFor("Profit, $lastYear")

        tapYearEndReport()

        val csv = read(sharedFiles(shareSheet())[0]).decodeToString()
        assertTrue(csv, csv.contains("\r\nSale,$lastYear-12-30,Agate slice,eBay,50.00,"))
        assertTrue(File(reportFolder(lastYear), "$lastYear-summary.pdf").isFile)
    }

    @Test
    fun bothFilesGoToTheShareUnderReportsAndTheYear() {
        setUpShare()
        openMoney()

        tapYearEndReport()
        shareSheet()
        connect()

        compose.waitUntil(5_000) { remote.files.size == 2 }
        assertEquals(
            File(reportFolder(thisYear), "$thisYear-sales-and-purchases.csv").readBytes().toList(),
            remote.files.getValue("Reports/$thisYear/$thisYear-sales-and-purchases.csv").toList(),
        )
        assertEquals(
            File(reportFolder(thisYear), "$thisYear-summary.pdf").readBytes().toList(),
            remote.files.getValue("Reports/$thisYear/$thisYear-summary.pdf").toList(),
        )
        waitFor("Saved on the phone. A copy goes to the share, in Reports/$thisYear.").assertIsDisplayed()
    }

    @Test
    fun withTheShareOutOfReachTheFilesAreStillMadeAndTheUploadWaits() {
        setUpShare()
        remote.unreachable = true
        openMoney()

        tapYearEndReport()
        assertEquals(2, sharedFiles(shareSheet()).size)
        connect()

        val waiting = settled()
        assertTrue(File(reportFolder(thisYear), "$thisYear-summary.pdf").isFile)
        assertTrue(remote.files.isEmpty())
        assertEquals(WorkInfo.State.ENQUEUED, waiting.state)
        assertEquals(1, waiting.runAttemptCount)

        remote.unreachable = false
        // The retry's wait is over.
        WorkManagerTestInitHelper.getTestDriver(app)!!.setInitialDelayMet(work().single().id)
        connect()
        compose.waitUntil(5_000) { remote.files.size == 2 }
    }

    @Test
    fun aRefusedLoginStopsTheUploadButKeepsTheReport() {
        setUpShare()
        remote.refused = true
        openMoney()

        tapYearEndReport()
        shareSheet()
        connect()

        assertEquals(WorkInfo.State.FAILED, settled().state)
        assertTrue(File(reportFolder(thisYear), "$thisYear-summary.pdf").isFile)
    }

    @Test
    fun withNoShareSetUpTheReportIsStillMadeAndSharedAndSaysHowToKeepACopy() {
        openMoney()

        tapYearEndReport()

        assertEquals(2, sharedFiles(shareSheet()).size)
        waitFor("Saved on the phone. Set up the share in Settings to keep a copy there.").assertIsDisplayed()
        assertTrue(work().isEmpty())
    }

    @Test
    fun makingItAgainSendsTheNewFiles() {
        setUpShare()
        openMoney()
        tapYearEndReport()
        shareSheet()
        connect()
        compose.waitUntil(5_000) { remote.files.size == 2 }

        sell("Geode", "15", SaleForm("$thisYear-02-02", Platform.Etsy, "45"))
        tapYearEndReport()
        shareSheet()
        connect()

        compose.waitUntil(5_000) {
            remote.files["Reports/$thisYear/$thisYear-sales-and-purchases.csv"]?.decodeToString()?.contains("Geode") == true
        }
    }

    @Test
    fun aYearSheOnlyBoughtStockInCanBePickedAndReported() {
        val stockYear = thisYear - 3
        onWorkerThread { app.purchases.add(PurchaseForm(name = "Old lot", date = "$stockYear-05-01", itemCost = "90", pieces = "10")) }
        openMoney()
        pickYear(stockYear)
        waitFor("No sales in $stockYear yet.")

        tapYearEndReport()

        val csv = read(sharedFiles(shareSheet())[0]).decodeToString()
        assertTrue(csv, csv.contains("\r\nPurchase,$stockYear-05-01,Old lot,Alibaba,"))
    }
}
