package com.crystallistings.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.camera.Flash
import com.crystallistings.app.camera.Lens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File

// Android's extras for a permission request and its answer (hidden constants on PackageManager).
private const val PERMISSION_NAMES = "android.content.pm.extra.REQUEST_PERMISSIONS_NAMES"
private const val PERMISSION_RESULTS = "android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS"

/** Integration: Take photos from a listing, through the real app, folders and index, with a fake camera. */
@RunWith(AndroidJUnit4::class)
class PhotoFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private val camera = FakeCamera()

    @Before
    fun useFakeCamera() {
        app.cameraFactory = { camera }
    }

    private fun grantCamera() = shadowOf(app).grantPermissions(Manifest.permission.CAMERA)

    private fun waitFor(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text, substring)
    }

    /** The editor opens on each photo taken: keep it as it is, back to the camera. */
    private fun keepAsIs() {
        waitFor("Keep as is").performClick()
    }

    private fun waitForDescription(description: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithContentDescription(description)
    }

    /** Starts a new listing and taps Take photos, which saves it first. */
    private fun takePhotosIntoNew(title: String) {
        waitFor("New listing").performClick()
        waitFor("Title").performTextInput(title)
        compose.onNodeWithText("Take photos").performScrollTo().performClick()
    }

    private fun listingFolder() = File(app.filesDir, "Crystals").walk().single { it.name == "listing.json" }.parentFile!!

    /**
     * Answers the camera permission request the app made, as if she tapped Allow or Don't allow. The answer
     * goes back the way Android sends it, so the activity can ask again afterwards.
     */
    private fun answerPermission(granted: Boolean) {
        val shadow = shadowOf(compose.activity)
        var request: Intent? = null
        // Reading the screen idles the main thread, where the request is made.
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Save")).fetchSemanticsNodes()
            request = shadow.nextStartedActivityForResult?.intent
            request != null
        }
        val asked = request!!.getStringArrayExtra(PERMISSION_NAMES)!!
        assertEquals(listOf(Manifest.permission.CAMERA), asked.toList())
        if (granted) grantCamera()
        val result = if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        val answer = Intent()
            .putExtra(PERMISSION_NAMES, asked)
            .putExtra(PERMISSION_RESULTS, intArrayOf(result))
        shadow.receiveResult(request, Activity.RESULT_OK, answer)
    }

    @Test
    fun photosTakenAreSavedIntoTheListingAndShownOnIt() {
        grantCamera()
        takePhotosIntoNew("Quartz necklace")

        waitFor("Saving to this listing · 0 photos").assertIsDisplayed()
        compose.onNodeWithText("Quartz necklace").assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 1 photo")
        compose.onNodeWithContentDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 2 photos")
        compose.onNodeWithContentDescription("Last photo").assertIsDisplayed()

        val folder = listingFolder()
        assertEquals(listOf("01.jpg", "02.jpg", "listing.json"), folder.list()!!.sorted())
        assertTrue(File(folder, "listing.json").readText().contains("\"01.jpg\",\n        \"02.jpg\""))

        compose.onNodeWithText("Done").performClick()
        waitForDescription("Photo 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo 2").assertIsDisplayed()
        compose.onNodeWithText("Save").assertExists()
    }

    @Test
    fun listingsShowTheCoverAndTheUpdatedCount() {
        grantCamera()
        takePhotosIntoNew("Quartz necklace")
        waitForDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 1 photo")
        compose.onNodeWithText("Done").performClick()
        waitForDescription("Photo 1")

        compose.onNodeWithContentDescription("Back").performClick()

        waitFor("1 photo", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Cover of Quartz necklace").assertIsDisplayed()
    }

    @Test
    fun aListingWithoutATitleDoesntOpenTheCamera() {
        grantCamera()
        waitFor("New listing").performClick()
        waitFor("Take photos").performScrollTo().performClick()

        waitFor("Add a title").assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").assertDoesNotExist()
    }

    @Test
    fun takingMorePhotosIntoASavedListingAddsToThem() {
        grantCamera()
        takePhotosIntoNew("Quartz necklace")
        waitForDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 1 photo")
        compose.onNodeWithText("Done").performClick()
        waitForDescription("Photo 1")

        compose.onNodeWithText("Take photos").performScrollTo().performClick()
        waitForDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 2 photos")
        compose.onNodeWithContentDescription("Close camera").performClick()

        waitForDescription("Photo 2").assertIsDisplayed()
        assertEquals(listOf("01.jpg", "02.jpg", "listing.json"), listingFolder().list()!!.sorted())
    }

    @Test
    fun flashAndFlipChangeHowTheNextShotIsTaken() {
        grantCamera()
        takePhotosIntoNew("Quartz necklace")

        waitForDescription("Flash off").performClick()
        compose.onNodeWithContentDescription("Flash on").performClick()
        compose.onNodeWithContentDescription("Flash auto").assertIsDisplayed()
        compose.onNodeWithContentDescription("Switch camera").performClick()
        compose.onNodeWithContentDescription("Take photo").performClick()
        keepAsIs()
        waitFor("Saving to this listing · 1 photo")

        assertEquals(listOf(FakeCamera.Settings(Lens.Front, Flash.Auto)), camera.shots)
    }

    @Test
    fun aShotTheCameraCouldntTakeSavesNothing() {
        grantCamera()
        camera.fails = true
        takePhotosIntoNew("Quartz necklace")

        waitForDescription("Take photo").performClick()

        waitFor("Couldn't take that photo. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Saving to this listing · 0 photos").assertIsDisplayed()
        assertEquals(listOf("listing.json"), listingFolder().list()!!.toList())
    }

    @Test
    fun theCameraAsksForPermissionAndExplainsWhyIfRefused() {
        takePhotosIntoNew("Quartz necklace")

        answerPermission(granted = false)

        waitFor("Allow the camera to take photos").assertIsDisplayed()
        compose.onNodeWithText("Photos go straight into this listing", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").assertDoesNotExist()

        compose.onNodeWithText("Allow camera").performClick()
        answerPermission(granted = true)

        waitForDescription("Take photo").assertIsDisplayed()
    }

    @Test
    fun closingTheExplanationGoesBackToTheListing() {
        takePhotosIntoNew("Quartz necklace")
        answerPermission(granted = false)

        waitFor("Not now").performClick()

        waitFor("Take photos").assertIsDisplayed()
    }

    @Test
    fun openSettingsSendsHerToTheAppsSettings() {
        takePhotosIntoNew("Quartz necklace")
        answerPermission(granted = false)

        waitFor("Open settings").performClick()

        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:${app.packageName}", intent.dataString)
    }
}
