package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.crystallistings.domain.SambaSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Integration: each bulk purchase is kept on the share too, through the real app, folders and WorkManager (its test
 * driver standing in for the network), with the share kept in memory; and Rebuild from share brings purchases back.
 */
@RunWith(AndroidJUnit4::class)
class PurchaseSyncFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val remote = FakeRemoteFiles()
    private val today = LocalDate.now()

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
    }

    @After
    fun close() {
        scenario?.close()
    }

    private fun setUpShare() {
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
    }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        val shown = hasText(text) and !isSelectable()
        compose.waitUntil(10_000) { compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(shown)
    }

    private fun type(label: String, text: String) =
        compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo().performTextInput(text)

    /** Logs Quartz points on Money's Add purchase, and waits for it on the list. */
    private fun logQuartz() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Bulk purchases")
        compose.onNodeWithText("Add purchase").performClick()
        waitFor("Item cost")
        type("Name", "Quartz points")
        type("Item cost", "180")
        type("Pieces", "30")
        type("Cost per piece", "9.00")
        compose.onNodeWithText("Save").performClick()
        waitFor("Quartz points, 30 pcs")
    }

    private fun quartz() = app.purchases.all().single()

    private fun folder() = "Purchases/${today}_quartz-points_${quartz().id}"

    private fun work() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("purchase-${quartz().id}").get()

    private fun connect() {
        work().forEach { WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(it.id) }
    }

    /** The send once its try is over: a CoroutineWorker carries on after the test driver hands it over. */
    private fun settled(): WorkInfo {
        compose.waitUntil(5_000) { work().single().state != WorkInfo.State.RUNNING }
        return work().single()
    }

    @Test
    fun aLoggedPurchaseGoesToTheShareOnceThePhoneHasANetwork() {
        setUpShare()
        logQuartz()

        assertEquals(WorkInfo.State.ENQUEUED, work().single().state)
        assertTrue(remote.files.isEmpty())
        connect()

        assertEquals(WorkInfo.State.SUCCEEDED, settled().state)
        val json = remote.files.getValue("${folder()}/purchase.json").decodeToString()
        assertTrue(json, json.contains("\"costPerPieceOverride\": 9.00"))
    }

    @Test
    fun withTheShareOutOfReachThePurchaseWaitsAndGoesLater() {
        setUpShare()
        remote.unreachable = true
        logQuartz()
        connect()

        val waiting = settled()
        assertEquals(WorkInfo.State.ENQUEUED, waiting.state)
        assertEquals(1, waiting.runAttemptCount)
        assertTrue(remote.files.isEmpty())

        remote.unreachable = false
        // The retry's wait is over.
        WorkManagerTestInitHelper.getTestDriver(app)!!.setInitialDelayMet(work().single().id)
        connect()
        compose.waitUntil(5_000) { remote.files.containsKey("${folder()}/purchase.json") }
    }

    @Test
    fun aRefusedLoginStopsTheSendButKeepsThePurchase() {
        setUpShare()
        remote.refused = true
        logQuartz()
        connect()

        assertEquals(WorkInfo.State.FAILED, settled().state)
        assertEquals("Quartz points", quartz().name)
    }

    @Test
    fun withNoShareSetUpThePurchaseIsKeptOnThePhoneAndNothingIsQueued() {
        logQuartz()

        assertEquals("Quartz points", quartz().name)
        assertTrue(work().isEmpty())
    }

    @Test
    fun rebuildFromShareBringsPurchasesBackToMoney() {
        setUpShare()
        remote.files["Purchases/2026-11-28_lot_p1q2/purchase.json"] =
            """
            {"id": "p1q2", "name": "Agate slices", "date": "2026-11-28", "supplier": "ebay", "itemCost": 60,
             "shipping": 0, "duties": 0, "salesTax": 0, "pieces": 12, "notes": "",
             "costPerPieceOverride": null, "receipt": null, "createdAt": "2026-11-28T20:00:00Z"}
            """.trimIndent().encodeToByteArray()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Test connection")

        compose.onNodeWithText("Rebuild from share").performScrollTo().performClick()

        waitFor("Added 1 purchase from the share").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to listings").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor("Agate slices, 12 pcs").assertIsDisplayed()
    }
}
