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
    private var shares = 0
    private val clipboard = ApplicationProvider.getApplicationContext<Context>()
        .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun show(
        initial: ListingForm = ListingForm(""),
        errors: FormErrors = FormErrors(),
        status: String? = null,
        whyNoShare: String? = null,
    ) {
        compose.setContent {
            ListingScreen(
                initial = initial,
                errors = errors,
                status = status,
                onSave = { saved += it },
                onBack = { backs++ },
                onShare = { shares++ },
                whyNoShare = whyNoShare,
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

    @Test
    fun copyForPostingCopiesTheDescriptionAsTyped() {
        show(initial = ListingForm("Quartz point", "Clear quartz", "24"))

        compose.onNodeWithText("Description").performTextInput("Lemurian ")
        compose.onNodeWithText("Copy for posting").performClick()

        assertEquals("Lemurian Clear quartz", clipboard.primaryClip?.getItemAt(0)?.text.toString())
        compose.onNodeWithText("Description copied").assertIsDisplayed()
    }

    @Test
    fun copyForPostingWithNoDescriptionCopiesNothingAndSaysSo() {
        show(initial = ListingForm("Quartz point", "", "24"))

        compose.onNodeWithText("Copy for posting").performClick()

        assertFalse(clipboard.hasPrimaryClip())
        compose.onNodeWithText("Write a description to copy").assertIsDisplayed()
    }

    @Test
    fun sharePhotosOpensTheShareSheet() {
        show()

        compose.onNodeWithText("Share photos").assertIsEnabled().performClick()

        assertEquals(1, shares)
    }

    @Test
    fun shareIsOffWithTheReasonWhenItCantBeShared() {
        show(whyNoShare = "Take photos to share them")

        compose.onNodeWithText("Share photos").assertIsNotEnabled().performClick()

        assertEquals(0, shares)
        compose.onNodeWithText("Take photos to share them").assertIsDisplayed()
    }
}
