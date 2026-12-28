package com.crystallistings.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingForm
import com.crystallistings.domain.FormErrors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The listing's photo grid: hold and drag to reorder, delete after confirming, and the same by TalkBack. */
@RunWith(AndroidJUnit4::class)
class PhotoGridTest {

    @get:Rule
    val compose = createComposeRule()

    private val folder = File("/listing")
    private val one = File(folder, "01.jpg")
    private val two = File(folder, "02.jpg")
    private val three = File(folder, "03.mp4")
    private val four = File(folder, "04.jpg")
    private val five = File(folder, "05.jpg")

    private val moves = mutableListOf<Pair<File, Int>>()
    private val deletes = mutableListOf<File>()
    private val opened = mutableListOf<File>()

    private fun show(photos: List<File> = listOf(one, two, three)) {
        compose.setContent {
            ListingScreen(
                initial = ListingForm("Quartz necklace"),
                errors = FormErrors(),
                status = "On phone",
                onSave = {},
                onBack = {},
                photos = photos,
                onMovePhoto = { file, to -> moves += file to to },
                onDeletePhoto = { deletes += it },
                onOpenPhoto = { opened += it },
            )
        }
    }

    /** The labels of the TalkBack actions on [node], in order. */
    private fun actionsOf(node: SemanticsNodeInteraction): List<String> =
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    /** Runs the TalkBack action labelled [label] on this node, as TalkBack's actions menu would. */
    private fun SemanticsNodeInteraction.performAction(label: String) {
        val actions = fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        compose.runOnUiThread { actions.single { it.label == label }.action() }
        compose.waitForIdle()
    }

    @Test
    fun theGridSaysHowManyThereAreAndHowToReorderThem() {
        show()

        compose.onNodeWithText("Photos and video · 3").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Hold and drag to reorder").assertIsDisplayed()
    }

    @Test
    fun aListingWithoutPhotosHasNoGridHeading() {
        show(photos = emptyList())

        compose.onNodeWithText("Photos and video", substring = true).assertDoesNotExist()
    }

    @Test
    fun deletingAPhotoAsksFirstAndCancelKeepsIt() {
        show()

        compose.onNodeWithContentDescription("Delete photo 2").performScrollTo().performClick()

        compose.onNodeWithText("Delete photo 2?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Delete photo 2?").assertDoesNotExist()
        assertEquals(emptyList<File>(), deletes)
    }

    @Test
    fun confirmingDeletesThatPhoto() {
        show()

        compose.onNodeWithContentDescription("Delete photo 2").performScrollTo().performClick()
        compose.onNodeWithText("Delete").performClick()

        assertEquals(listOf(two), deletes)
        compose.onNodeWithText("Delete photo 2?").assertDoesNotExist()
    }

    @Test
    fun aVideoIsCalledAVideoWhenDeleting() {
        show()

        compose.onNodeWithContentDescription("Delete video 3").performScrollTo().performClick()
        compose.onNodeWithText("Delete video 3?").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()

        assertEquals(listOf(three), deletes)
    }

    @Test
    fun talkBackCanMoveAPhotoEarlierOrLater() {
        show()

        compose.onNodeWithContentDescription("Photo 2").performAction("Move earlier")
        compose.onNodeWithContentDescription("Photo 2").performAction("Move later")

        assertEquals(listOf(two to 0, two to 2), moves)
    }

    @Test
    fun talkBackOffersOnlyTheMovesThatArePossible() {
        show()

        assertEquals(listOf("Move later", "Delete"), actionsOf(compose.onNodeWithContentDescription("Photo 1")))
        assertEquals(
            listOf("Move earlier", "Move later", "Delete"),
            actionsOf(compose.onNodeWithContentDescription("Photo 2")),
        )
        assertEquals(listOf("Move earlier", "Delete"), actionsOf(compose.onNodeWithContentDescription("Video 3")))
    }

    @Test
    fun aSinglePhotoCantBeMoved() {
        show(photos = listOf(one))

        assertEquals(listOf("Delete"), actionsOf(compose.onNodeWithContentDescription("Photo 1")))
        compose.onNodeWithText("Hold and drag to reorder").assertDoesNotExist()
    }

    @Test
    fun talkBackCanDeleteAfterConfirming() {
        show()

        compose.onNodeWithContentDescription("Photo 1").performAction("Delete")
        compose.onNodeWithText("Delete photo 1?").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()

        assertEquals(listOf(one), deletes)
    }

    /** Holds [from], then drags it by [by] and lets go. */
    private fun drag(from: SemanticsNodeInteraction, by: Offset, hold: Boolean = true) {
        from.performScrollTo().performTouchInput {
            down(center)
            if (hold) advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(by / 10f) }
            up()
        }
    }

    @Test
    fun holdingAndDraggingAPhotoOntoAnotherMovesItThere() {
        show(photos = listOf(one, two, three, four, five))
        val tile = compose.onNodeWithContentDescription("Photo 1").fetchSemanticsNode().size

        // Two cells to the right, then down a row: over the sixth cell, past the last photo, so it goes last.
        drag(compose.onNodeWithContentDescription("Photo 1"), Offset(tile.width * 2.2f, tile.height * 1.1f))

        assertEquals(listOf(one to 4), moves)
    }

    @Test
    fun draggingOneCellLeftMovesItEarlier() {
        show(photos = listOf(one, two, three, four, five))
        val tile = compose.onNodeWithContentDescription("Photo 1").fetchSemanticsNode().size

        drag(compose.onNodeWithContentDescription("Photo 4"), Offset(-tile.width * 1.1f, 0f))

        assertEquals(listOf(four to 2), moves)
    }

    @Test
    fun droppingAPhotoWhereItStartedMovesNothing() {
        show()

        drag(compose.onNodeWithContentDescription("Photo 2"), Offset(4f, 4f))

        assertEquals(emptyList<Pair<File, Int>>(), moves)
    }

    @Test
    fun aQuickSwipeWithoutHoldingMovesNothing() {
        show(photos = listOf(one, two, three, four, five))
        val tile = compose.onNodeWithContentDescription("Photo 1").fetchSemanticsNode().size

        drag(compose.onNodeWithContentDescription("Photo 1"), Offset(tile.width * 2.2f, 0f), hold = false)

        assertEquals(emptyList<Pair<File, Int>>(), moves)
    }

    @Test
    fun holdingAnEmptyCellPicksUpNothing() {
        show(photos = listOf(one, two, three, four, five))
        val tile = compose.onNodeWithContentDescription("Photo 5").fetchSemanticsNode()

        // The cell right of photo 5 is empty: hold there and drag onto photo 1.
        compose.onNodeWithContentDescription("Photo 5").performScrollTo().performTouchInput {
            val empty = center + Offset(tile.size.width * 1.1f, 0f)
            down(empty)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(-tile.size.width * 0.15f, -tile.size.height * 0.11f)) }
            up()
        }

        assertEquals(emptyList<Pair<File, Int>>(), moves)
    }

    @Test
    fun tappingAPhotoOpensItInTheEditor() {
        show()

        compose.onNodeWithContentDescription("Photo 2").performScrollTo().performClick()

        assertEquals(listOf(two), opened)
    }

    @Test
    fun tappingAVideoOpensIt() {
        show()

        compose.onNodeWithContentDescription("Video 3", substring = true).performScrollTo().performClick()

        assertEquals(listOf(three), opened)
    }

    @Test
    fun talkBackOffersToEditAPhotoAndToPlayAVideo() {
        show()

        val photo = compose.onNodeWithContentDescription("Photo 1")
        assertEquals("Edit", photo.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        photo.performSemanticsAction(SemanticsActions.OnClick)
        val video = compose.onNodeWithContentDescription("Video 3", substring = true)
        assertEquals("Play", video.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)?.label)
        video.performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf(one, three), opened)
    }
}
