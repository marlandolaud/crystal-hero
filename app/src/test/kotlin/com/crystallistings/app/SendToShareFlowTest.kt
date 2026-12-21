package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.SambaSettings
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors

/**
 * Integration: Send to share through the real app, folders, index and WorkManager (its test driver standing in
 * for the network), with the share kept in memory.
 */
@RunWith(AndroidJUnit4::class)
class SendToShareFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val remote = FakeRemoteFiles()
    private lateinit var id: String

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
        app.remoteFiles = { remote }
        // Off the main thread: Room won't be used on it.
        id = onWorkerThread { (app.listings.create(ListingForm("Quartz necklace")) as SaveResult.Saved).listing.id }
        onWorkerThread {
            repeat(2) { n ->
                val capture = app.listings.newCapture(id)
                capture.writeText("photo $n")
                app.listings.addPhoto(id, capture)
            }
        }
    }

    private fun <T> onWorkerThread(block: () -> T): T = Executors.newSingleThreadExecutor().submit(block).get()

    /** Waits for [text] to show, and returns it; never a Listings filter chip, which may say On share too. */
    private fun waitFor(text: String): SemanticsNodeInteraction {
        val shown = hasText(text) and !isSelectable()
        compose.waitUntil(5_000) { compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(shown)
    }

    private fun work() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("send-$id").get()

    private fun network() = WorkManagerTestInitHelper.getTestDriver(app)!!

    /** Opens the listing and taps Send to share, which comes back to Listings. */
    private fun sendToShare() {
        waitFor("Quartz necklace").performClick()
        waitFor("Send to share").performScrollTo().performClick()
        waitFor("New listing")
    }

    /** Lets the network constraint be met, as when the phone joins Wi-Fi. */
    private fun connect() {
        work().forEach { network().setAllConstraintsMet(it.id) }
    }

    @Test
    fun sendToShareUploadsTheListingAndListingsShowItOnShare() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()

            waitFor("On share").assertIsDisplayed()
            val folder = app.listings.folderPath(id)
            assertEquals(setOf("$folder/01.jpg", "$folder/02.jpg", "$folder/listing.json"), remote.files.keys)
            assertEquals(ListingStatus.Uploaded, onWorkerThread { app.listings.get(id)!!.status })
        }
    }

    @Test
    fun nothingIsSentUntilSheTapsSendToShare() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Save").performClick()
            waitFor("New listing")

            assertTrue(WorkManager.getInstance(app).getWorkInfosByTag("send-to-share").get().isEmpty())
            assertTrue(remote.files.isEmpty())
            waitFor("On phone").assertIsDisplayed()
        }
    }

    @Test
    fun withoutWiFiTheListingWaitsForHomeWiFi() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()

            waitFor("Waiting for home Wi-Fi").assertIsDisplayed()
            assertTrue(remote.files.isEmpty())
        }
    }

    @Test
    fun withTheServerOutOfReachItWaitsAndGoesOnceItIsReachable() {
        remote.unreachable = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()
            waitFor("Waiting for home Wi-Fi").assertIsDisplayed()
            assertEquals(1, work().single().runAttemptCount)

            remote.unreachable = false
            // The retry's wait is over.
            network().setInitialDelayMet(work().single().id)
            connect()

            waitFor("On share").assertIsDisplayed()
        }
    }

    @Test
    fun whileItUploadsListingsShowHowManyFilesAreOnTheShare() {
        remote.holdAfter(1)
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()

            waitFor("Uploading 1 of 2").assertIsDisplayed()
            remote.release()
            waitFor("On share").assertIsDisplayed()
        }
    }

    @Test
    fun withTheShareNotSetUpSheIsToldToSetItUpAndNothingIsQueued() {
        app.settings.samba = SambaSettings()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            waitFor("Send to share").performScrollTo().performClick()

            waitFor("Set up the share in Settings first").assertIsDisplayed()
            assertTrue(work().isEmpty())
            // Still on the listing, and Save still works.
            compose.onNodeWithText("Save").performClick()
            waitFor("New listing")
        }
    }

    @Test
    fun aListingBeingSentShowsItsProgressAndCantBeSentAgain() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            waitFor("Quartz necklace").performClick()

            waitFor("Waiting for home Wi-Fi").assertIsDisplayed()
            compose.onNodeWithText("Send to share").assertDoesNotExist()
        }
    }

    @Test
    fun aListingOnTheShareCantBeSentAgain() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()
            waitFor("On share").performClick()

            waitFor("Save")
            compose.onNodeWithText("Send to share").assertDoesNotExist()
        }
    }

    @Test
    fun uploadsWaitForWiFiUnlessSheAllowsMobileData() {
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            assertEquals(NetworkType.UNMETERED, work().single().constraints.requiredNetworkType)
        }
    }

    @Test
    fun withHomeWiFiOnlyOffAnyNetworkWillDo() {
        app.settings.homeWifiOnly = false
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            assertEquals(NetworkType.CONNECTED, work().single().constraints.requiredNetworkType)
        }
    }

    @Test
    fun whatSheTypedIsSavedBeforeItIsSent() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Quartz necklace").performClick()
            compose.onNode(hasText("Description") and hasSetTextAction()).performTextInput("Clear quartz point")
            waitFor("Send to share").performScrollTo().performClick()
            waitFor("New listing")
            connect()

            waitFor("On share")
            val json = remote.files.getValue("${app.listings.folderPath(id)}/listing.json").decodeToString()
            assertTrue(json, "Clear quartz point" in json)
        }
    }

    @Test
    fun aRefusedLoginStopsAtOnceAndSaysWhy() {
        remote.refused = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()

            waitFor("Couldn't send: Wrong username or password").assertIsDisplayed()
            assertEquals(WorkInfo.State.FAILED, work().single().state)
            assertEquals(1, work().single().runAttemptCount)
        }
    }

    @Test
    fun aShareThatKeepsCuttingFilesShortStopsAfterThreeTries() {
        remote.truncating = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()
            repeat(2) {
                waitFor("Waiting for home Wi-Fi")
                network().setInitialDelayMet(work().single().id)
                connect()
            }

            waitFor("Couldn't send: 01.jpg is 3 bytes on the share, not 7").assertIsDisplayed()
            assertEquals(WorkInfo.State.FAILED, work().single().state)
        }
    }

    /** Lets the retry's wait pass and the network constraint be met, so it tries again; returns once it has. */
    private fun retry() {
        network().setInitialDelayMet(work().single().id)
        connect()
        settle()
    }

    /** Waits for the try under way, if any, to finish. */
    private fun settle() = compose.waitUntil(5_000) { work().single().state != WorkInfo.State.RUNNING }

    @Test
    fun timeSpentWaitingForTheServerDoesntUseUpItsTries() {
        remote.unreachable = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()
            settle()
            repeat(2) { retry() }
            remote.unreachable = false
            remote.truncating = true

            repeat(2) {
                retry()
                assertEquals(WorkInfo.State.ENQUEUED, work().single().state)
            }
            retry()

            waitFor("Couldn't send: 01.jpg is 3 bytes on the share, not 7").assertIsDisplayed()
        }
    }

    @Test
    fun afterItCouldntBeSentSheCanSendItAgain() {
        remote.refused = true
        ActivityScenario.launch(MainActivity::class.java).use {
            sendToShare()
            connect()
            waitFor("Couldn't send: Wrong username or password")

            remote.refused = false
            sendToShare()
            connect()

            waitFor("On share").assertIsDisplayed()
        }
    }
}
