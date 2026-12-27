package com.crystallistings.app

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.ListingForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val saved = mutableListOf<ListingForm>()
    private var backs = 0
    private var copies = 0
    private var removals = 0
    private val clipboard = ApplicationProvider.getApplicationContext<Context>()
        .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun show(
        initial: ListingForm = ListingForm(""),
        errors: FormErrors = FormErrors(),
        status: String? = null,
        whyNoGallery: String? = null,
        inGallery: Boolean = false,
        copying: Boolean = false,
        downloading: Pair<Int, Int>? = null,
        downloadFailed: String? = null,
    ) {
        compose.setContent {
            ListingScreen(
                initial = initial,
                errors = errors,
                status = status,
                onSave = { saved += it },
                onBack = { backs++ },
                onCopyToGallery = { copies++ },
                onRemoveFromGallery = { removals++ },
                whyNoGallery = whyNoGallery,
                inGallery = inGallery,
                copying = copying,
                downloading = downloading,
                downloadFailed = downloadFailed,
            )
        }
    }

    @Test
    fun savesWhatSheTyped() {
        show()

        compose.onNodeWithText("Title").performTextInput("Quartz necklace")
        compose.onNodeWithText("Description").performTextInput("Clear quartz point")
        compose.onNodeWithText("Price").performTextInput("24.50")
        compose.onNodeWithText("Save").performClick()

        assertEquals(listOf(ListingForm("Quartz necklace", "Clear quartz point", "24.50")), saved)
    }

    @Test
    fun anExistingListingOpensFilledInWithItsStatus() {
        show(initial = ListingForm("Quartz necklace", "Clear quartz point", "24.50"), status = "On phone")

        compose.onNodeWithText("Title").assertTextContains("Quartz necklace")
        compose.onNodeWithText("Description").assertTextContains("Clear quartz point")
        compose.onNodeWithText("Price").assertTextContains("24.50")
        compose.onNodeWithText("On phone").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()

        assertEquals(listOf(ListingForm("Quartz necklace", "Clear quartz point", "24.50")), saved)
    }

    @Test
    fun showsWhyItCantBeSaved() {
        show(errors = FormErrors(title = "Add a title", price = "Enter a price like 24 or 24.50"))

        compose.onNodeWithText("Add a title").assertIsDisplayed()
        compose.onNodeWithText("Enter a price like 24 or 24.50").assertIsDisplayed()
    }

    @Test
    fun backLeavesTheScreen() {
        show()

        compose.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    private fun copied() = clipboard.primaryClip?.getItemAt(0)?.text?.toString()

    @Test
    fun theDescriptionsIconCopiesItAsTyped() {
        show(initial = ListingForm("Quartz point", "Clear quartz", "24"))

        compose.onNodeWithText("Description").performTextInput("Lemurian ")
        compose.onNodeWithContentDescription("Copy description").performClick()

        assertEquals("Lemurian Clear quartz", copied())
        compose.onNodeWithText("Description copied").assertIsDisplayed()
    }

    @Test
    fun theTitlesIconCopiesItAsTyped() {
        show(initial = ListingForm("Quartz point", "Clear quartz", "24"))

        compose.onNodeWithText("Title").performTextInput("Lemurian ")
        compose.onNodeWithContentDescription("Copy title").performClick()

        assertEquals("Lemurian Quartz point", copied())
        compose.onNodeWithText("Title copied").assertIsDisplayed()
    }

    @Test
    fun thePricesIconCopiesTheBareNumber() {
        show(initial = ListingForm("Quartz point", "Clear quartz", "24.50"))

        compose.onNodeWithText("Price").performTextInput("$ ")
        compose.onNodeWithContentDescription("Copy price").performClick()

        assertEquals("24.50", copied())
        compose.onNodeWithText("Price copied").assertIsDisplayed()
    }

    @Test
    fun theLatestCopysMessageShowsAtOnce() {
        show(initial = ListingForm("Quartz point", "Clear quartz", "24"))

        compose.onNodeWithContentDescription("Copy title").performClick()
        compose.onNodeWithText("Title copied").assertIsDisplayed()
        compose.onNodeWithContentDescription("Copy price").performClick()

        compose.onNodeWithText("Price copied").assertIsDisplayed()
    }

    @Test
    fun anEmptyDescriptionCopiesNothingAndSaysSo() {
        show(initial = ListingForm("Quartz point", "", "24"))

        compose.onNodeWithContentDescription("Copy description").performClick()

        assertFalse(clipboard.hasPrimaryClip())
        compose.onNodeWithText("Write a description to copy").assertIsDisplayed()
    }

    @Test
    fun anEmptyTitleCopiesNothingAndSaysSo() {
        show(initial = ListingForm(" "))

        compose.onNodeWithContentDescription("Copy title").performClick()

        assertFalse(clipboard.hasPrimaryClip())
        compose.onNodeWithText("Write a title to copy").assertIsDisplayed()
    }

    @Test
    fun anEmptyPriceCopiesNothingAndSaysSo() {
        show(initial = ListingForm("Quartz point", "Clear quartz", "$"))

        compose.onNodeWithContentDescription("Copy price").performClick()

        assertFalse(clipboard.hasPrimaryClip())
        compose.onNodeWithText("Write a price to copy").assertIsDisplayed()
    }

    @Test
    fun theCostHasNoCopyIcon() {
        show()

        compose.onNodeWithContentDescription("Copy cost").assertDoesNotExist()
    }

    @Test
    fun theOldShareAndCopyButtonsAreGone() {
        show()

        compose.onNodeWithText("Share photos").assertDoesNotExist()
        compose.onNodeWithText("Copy for posting").assertDoesNotExist()
    }

    @Test
    fun copyImagesToGalleryCopiesThem() {
        show()

        compose.onNodeWithText("Remove images from gallery").assertDoesNotExist()
        compose.onNodeWithText("Copy images to gallery").assertIsEnabled().performClick()

        assertEquals(1, copies)
    }

    @Test
    fun onceTheyAreInTheGalleryTheButtonRemovesThem() {
        // Even with no photos left in the listing: the copies are still there to remove.
        show(inGallery = true, whyNoGallery = "Take photos to copy them to the gallery")

        compose.onNodeWithText("Copy images to gallery").assertDoesNotExist()
        compose.onNodeWithText("Take photos to copy them to the gallery").assertDoesNotExist()
        compose.onNodeWithText("Remove images from gallery").assertIsEnabled().performClick()

        assertEquals(1, removals)
        assertEquals(0, copies)
    }

    @Test
    fun copyingIsOffWithTheReasonWhenItCantBeDone() {
        show(whyNoGallery = "Take photos to copy them to the gallery")

        compose.onNodeWithText("Copy images to gallery").assertIsNotEnabled().performClick()

        assertEquals(0, copies)
        compose.onNodeWithText("Take photos to copy them to the gallery").assertIsDisplayed()
    }

    @Test
    fun whileACopyIsRunningTheButtonIsOff() {
        show(copying = true)

        compose.onNodeWithText("Copying to the gallery…").assertIsDisplayed()
        compose.onNodeWithText("Copy images to gallery").assertIsNotEnabled()
    }

    @Test
    fun whileItsFilesComeBackFromTheShareCopyingIsOffAndSaysHowFarAlong() {
        show(downloading = 1 to 3)

        compose.onNodeWithText("Downloading from the share · 1 of 3").assertIsDisplayed()
        compose.onNodeWithText("Copy images to gallery").assertIsNotEnabled().performClick()

        assertEquals(0, copies)
    }

    @Test
    fun beforeTheFirstFileIsCountedItSaysItIsDownloading() {
        show(downloading = 0 to 0)

        compose.onNodeWithText("Downloading from the share…").assertIsDisplayed()
    }

    @Test
    fun aDownloadThatFailedSaysWhyAndTryAgainCopiesAgain() {
        show(downloadFailed = "Couldn't reach the share. Check you're on home Wi-Fi, then try again.")

        compose.onNodeWithText("Couldn't reach the share. Check you're on home Wi-Fi, then try again.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()

        assertEquals(1, copies)
    }
}
