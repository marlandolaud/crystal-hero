package com.crystallistings.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.Platform
import com.crystallistings.domain.SaleForm
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * UI test on a device or emulator: Year-end report hands the system share sheet the year's CSV and PDF through the
 * device's own FileProvider, and the real WorkManager sends both to the share (kept in memory).
 */
@RunWith(AndroidJUnit4::class)
class YearEndReportDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val thisYear = LocalDate.now().year
    private val share = MemoryShare()

    /** One sale this year and the share set up; the share sheet's intent caught, not shown. Ends with a clean app. */
    private val sale = object : ExternalResource() {
        override fun before() {
            clear()
            val id = (app.listings.create(ListingForm("Quartz necklace", otherCost = "8")) as SaveResult.Saved).listing.id
            app.listings.markSold(id, SaleForm("$thisYear-01-01", Platform.Depop, "24", fees = "3"))
            app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
            app.remoteFiles = { share }
            Intents.init()
            Intents.intending(hasAction(Intent.ACTION_CHOOSER))
                .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        }

        override fun after() {
            Intents.release()
            clear()
        }

        private fun clear() {
            WorkManager.getInstance(app).cancelAllWork().result.get()
            WorkManager.getInstance(app).pruneWork().result.get()
            app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
            encryptedPrefs(app).edit().clear().commit()
            File(app.filesDir, "Crystals").deleteRecursively()
            File(app.filesDir, "Reports").deleteRecursively()
            app.listings.rebuildIndex()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(sale).around(compose)

    private fun waitFor(text: String) {
        compose.waitUntil(15_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theReportGoesToTheShareSheetAndTheShare() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Year-end report (CSV + PDF)")
        compose.onAllNodes(hasText("Year-end report (CSV + PDF)"))[0].performScrollTo().performClick()
        waitFor("Saved on the phone. A copy goes to the share, in Reports/$thisYear.")

        val chooser = Intents.getIntents().single { it.action == Intent.ACTION_CHOOSER }
        @Suppress("DEPRECATION")
        val sent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND_MULTIPLE, sent.action)
        @Suppress("DEPRECATION")
        val uris = sent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        // Android names CSV text/csv or, on some versions, text/comma-separated-values.
        val types = uris.map { app.contentResolver.getType(it) }
        assertTrue(types.toString(), types[0] in setOf("text/csv", "text/comma-separated-values"))
        assertEquals("application/pdf", types[1])
        val folder = File(app.filesDir, "Reports/$thisYear")
        val csv = File(folder, "$thisYear-sales-and-purchases.csv").readBytes()
        val pdf = File(folder, "$thisYear-summary.pdf").readBytes()
        assertArrayEquals(csv, app.contentResolver.openInputStream(uris[0])!!.use { it.readBytes() })
        assertArrayEquals(pdf, app.contentResolver.openInputStream(uris[1])!!.use { it.readBytes() })
        assertTrue(csv.decodeToString().contains("\r\nSale,$thisYear-01-01,Quartz necklace,Depop,24.00,"))

        compose.waitUntil(15_000) { share.files.size == 2 }
        assertArrayEquals(csv, share.files["Reports/$thisYear/$thisYear-sales-and-purchases.csv"])
        assertArrayEquals(pdf, share.files["Reports/$thisYear/$thisYear-summary.pdf"])
    }
}
