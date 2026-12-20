package com.crystallistings.app.camera

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.CrystalApplication
import com.crystallistings.app.FakeCamera
import com.crystallistings.app.ListingsViewModel
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.SaveResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import kotlin.concurrent.thread

/** The camera route on its own, with the app's real listings and a fake camera. */
@RunWith(AndroidJUnit4::class)
class CameraRouteTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private var closed = 0

    private fun waitFor(matcher: SemanticsMatcher) =
        compose.waitUntil(5_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /** Saves a listing off the main thread, where Room refuses to run. */
    private fun newListing(): String {
        var saved: Result<SaveResult>? = null
        val listings = app.listings
        thread { saved = runCatching { listings.create(ListingForm("Quartz necklace")) } }.join()
        return (saved!!.getOrThrow() as SaveResult.Saved).listing.id
    }

    private fun listingFolder() = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!

    private fun show(id: String) {
        val viewModel = ListingsViewModel(app.listings)
        compose.setContent { CameraRoute(viewModel, id, FakeCamera(), onDone = { closed++ }) }
    }

    private fun refuseCamera() {
        val shadow = shadowOf(compose.activity)
        var request: Intent? = null
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Save")).fetchSemanticsNodes()
            request = shadow.nextStartedActivityForResult?.intent
            request != null
        }
        val answer = Intent()
            .putExtra("android.content.pm.extra.REQUEST_PERMISSIONS_NAMES", arrayOf(Manifest.permission.CAMERA))
            .putExtra("android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS", intArrayOf(PackageManager.PERMISSION_DENIED))
        shadow.receiveResult(request, Activity.RESULT_OK, answer)
        waitFor(hasText("Allow the camera to take photos"))
    }

    @Test
    fun theRecordingTimeCountsUpWhileRecording() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        show(newListing())
        waitFor(hasContentDescription("Take photo"))
        compose.onNodeWithText("Video").performClick()
        waitFor(hasContentDescription("Start recording"))
        compose.onNodeWithContentDescription("Start recording").performClick()
        waitFor(hasText("0:00"))

        compose.mainClock.advanceTimeBy(2_100)

        waitFor(hasText("0:02"))
    }

    @Test
    fun aListingThatIsNoLongerOnThePhoneClosesTheCamera() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)

        show("zzzz")

        compose.waitUntil(5_000) { closed == 1 }
    }

    @Test
    fun aShotIntoAListingRemovedMeanwhileIsReportedNotACrash() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        show(newListing())
        waitFor(hasContentDescription("Take photo"))

        listingFolder().deleteRecursively()
        compose.onNodeWithContentDescription("Take photo").performClick()

        waitFor(hasText("Couldn't take that photo. Try again."))
    }

    @Test
    fun allowingTheCameraInSettingsOpensItOnReturn() {
        show(newListing())
        refuseCamera()

        // She turns the camera on in the app's settings, then comes back.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitFor(hasContentDescription("Take photo"))
    }

    @Test
    fun theRefusedExplanationSurvivesARotationWithoutAskingAgain() {
        val viewModel = ListingsViewModel(app.listings)
        val id = newListing()
        val restoration = StateRestorationTester(compose)
        restoration.setContent { CameraRoute(viewModel, id, FakeCamera(), onDone = { closed++ }) }
        refuseCamera()

        restoration.emulateSavedInstanceStateRestore()

        waitFor(hasText("Allow the camera to take photos"))
        assertEquals(null, shadowOf(compose.activity).nextStartedActivityForResult)
    }
}
