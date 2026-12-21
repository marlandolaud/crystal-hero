package com.crystallistings.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.FormErrors
import com.crystallistings.domain.ListingForm
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The listing's Remove from phone button, its question, and the thumbnails left once it is done. */
@RunWith(AndroidJUnit4::class)
class RemoveFromPhoneScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var removes = 0

    private fun show(
        removable: Boolean = true,
        photos: List<File> = emptyList(),
        thumbnailsOnly: Boolean = false,
    ) {
        compose.setContent {
            ListingScreen(
                initial = ListingForm("Quartz necklace"),
                errors = FormErrors(),
                status = "On share",
                onSave = {},
                onBack = {},
                photos = photos,
                thumbnailsOnly = thumbnailsOnly,
                onRemoveFromPhone = if (removable) ({ removes++ }) else null,
            )
        }
    }

    @Test
    fun removeFromPhoneAsksFirstAndRemovesOnceSheSaysSo() {
        show()

        compose.onNodeWithText("Remove from phone").performScrollTo().performClick()
        compose.onNodeWithText("Remove from phone?").assertIsDisplayed()
        assertEquals(0, removes)
        compose.onNodeWithText("Remove").performClick()

        assertEquals(1, removes)
        assertEquals(0, compose.onAllNodesWithText("Remove from phone?").size())
    }

    @Test
    fun cancelKeepsTheFiles() {
        show()

        compose.onNodeWithText("Remove from phone").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(0, removes)
        assertEquals(0, compose.onAllNodesWithText("Remove from phone?").size())
    }

    @Test
    fun removeFromPhoneIsOnlyOfferedWhenItCanBeDone() {
        show(removable = false)

        assertEquals(0, compose.onAllNodesWithText("Remove from phone").size())
    }

    @Test
    fun onlyThumbnailsLeftShowsThemWithNothingToEdit() {
        show(
            removable = false,
            photos = listOf(File("/thumbs/01.jpg.jpg"), File("/thumbs/02.mp4.jpg")),
            thumbnailsOnly = true,
        )

        compose.onNodeWithText("Photos and video · 2").assertIsDisplayed()
        compose.onNodeWithText("On the share. Only thumbnails are on this phone.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Video 2").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithContentDescription("Delete photo 1").size())
        assertEquals(0, compose.onAllNodesWithText("Hold and drag to reorder").size())
        // Nothing to add photos to until they are back on the phone.
        assertEquals(0, compose.onAllNodesWithText("Take photos").size())
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithText(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text))

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescription(text: String) =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(text))

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.size() = fetchSemanticsNodes().size
}
