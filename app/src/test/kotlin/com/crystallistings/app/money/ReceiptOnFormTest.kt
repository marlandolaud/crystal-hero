package com.crystallistings.app.money

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.PurchaseErrors
import com.crystallistings.domain.PurchaseForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The receipt on the purchase form: a thumbnail of it, and the full-screen view it opens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReceiptOnFormTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    /** A real 300×600 PNG, as a phone screenshot of a receipt would be. */
    private fun receiptImage(): File = folder.newFile("receipt.png").apply {
        val bitmap = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(receipt: File?) {
        compose.setContent {
            AddPurchaseScreen(
                initial = PurchaseForm(name = "Quartz points"),
                errors = PurchaseErrors(),
                receipt = receipt?.let(Uri::fromFile),
                onPickReceipt = {},
                onSave = {},
                onBack = {},
            )
        }
    }

    private fun waitForNode(matcher: SemanticsMatcher) =
        compose.waitUntil(5_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun aReceiptShowsAsAThumbnail() {
        show(receiptImage())

        waitForNode(hasContentDescription("Receipt"))
        compose.onNode(hasContentDescription("Receipt")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Change receipt").assertIsDisplayed()
        compose.onAllNodes(hasText("No receipt yet")).assertCountEquals(0)
    }

    @Test
    fun withoutAReceiptItSaysSo() {
        show(null)

        compose.onNodeWithText("No receipt yet").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Add receipt").assertIsDisplayed()
        compose.onAllNodes(hasContentDescription("Receipt")).assertCountEquals(0)
    }

    @Test
    fun aReceiptMissingFromThePhoneShowsAPlaceholder() {
        show(File(folder.root, "gone.png"))

        waitForNode(hasText("Receipt can't be shown"))
        compose.onNodeWithText("Receipt can't be shown").performScrollTo().assertIsDisplayed()
        compose.onAllNodes(hasContentDescription("Receipt")).assertCountEquals(0)
    }

    @Test
    fun aReceiptThatIsntAPictureShowsAPlaceholder() {
        show(folder.newFile("receipt.jpg").apply { writeText("not a picture") })

        waitForNode(hasText("Receipt can't be shown"))
        compose.onAllNodes(hasContentDescription("Receipt")).assertCountEquals(0)
    }

    private val thumbnail get() = compose.onNode(hasContentDescription("Receipt") and hasClickAction())

    private fun openReceipt() {
        waitForNode(hasContentDescription("Receipt") and hasClickAction())
        thumbnail.performScrollTo().performClick()
        compose.onNodeWithContentDescription("Close receipt").assertIsDisplayed()
    }

    /** The full-screen picture, which fills the screen's width. */
    private fun fullScreenReceipt(): SemanticsNodeInteraction {
        waitForNode(hasContentDescription("Receipt") and hasClickAction().not())
        return compose.onNode(hasContentDescription("Receipt") and hasClickAction().not())
    }

    @Test
    fun tappingTheThumbnailOpensTheReceiptFullScreen() {
        show(receiptImage())

        openReceipt()

        val screen = compose.onRoot().getBoundsInRoot()
        val picture = fullScreenReceipt().assertIsDisplayed().getBoundsInRoot()
        // A 300×600 receipt fitted to a tall phone screen fills its width.
        assertEquals(screen.width.value, picture.width.value, 1f)
        compose.onAllNodes(hasText("Save")).assertCountEquals(0)
    }

    @Test
    fun theCloseButtonReturnsToTheFormAsSheLeftIt() {
        show(receiptImage())
        compose.onNodeWithText("Quartz points").performTextReplacement("Amethyst points")
        openReceipt()

        compose.onNodeWithContentDescription("Close receipt").performClick()

        compose.onAllNodes(hasContentDescription("Close receipt")).assertCountEquals(0)
        compose.onNodeWithText("Amethyst points").assertIsDisplayed()
        thumbnail.assertExists()
    }

    @Test
    fun backClosesTheReceipt() {
        show(receiptImage())
        openReceipt()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onAllNodes(hasContentDescription("Close receipt")).assertCountEquals(0)
        compose.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test
    fun backOnTheFormStillGoesBack() {
        var back = 0
        compose.setContent {
            AddPurchaseScreen(
                initial = PurchaseForm(),
                errors = PurchaseErrors(),
                receipt = null,
                onPickReceipt = {},
                onSave = {},
                onBack = { back++ },
            )
        }

        compose.onNodeWithContentDescription("Back to money").performClick()

        assertEquals(1, back)
    }

    @Test
    fun aReceiptThatCantBeShownDoesntOpen() {
        show(File(folder.root, "gone.png"))
        waitForNode(hasText("Receipt can't be shown"))

        compose.onNodeWithText("Receipt can't be shown").performScrollTo().performClick()

        compose.onAllNodes(hasContentDescription("Close receipt")).assertCountEquals(0)
    }

    @Test
    fun pinchingZoomsInAndDraggingMovesTheZoomedReceipt() {
        show(receiptImage())
        openReceipt()
        val fitted = fullScreenReceipt().getBoundsInRoot()

        // A pinch before the picture has loaded does nothing, so pinch until it has.
        compose.waitUntil(5_000) {
            compose.onRoot().performTouchInput {
                pinch(center - Offset(10f, 10f), center - Offset(200f, 200f), center + Offset(10f, 10f), center + Offset(200f, 200f))
            }
            fullScreenReceipt().getBoundsInRoot().width > fitted.width * 2
        }
        val zoomed = fullScreenReceipt().getBoundsInRoot()

        compose.onRoot().performTouchInput { swipe(center, center + Offset(100f, 0f)) }
        compose.waitForIdle()
        val dragged = fullScreenReceipt().getBoundsInRoot()
        assertTrue("dragging right moves it right", dragged.left > zoomed.left)
        assertTrue("it stays covering the screen's left edge", dragged.left.value <= 0f)
    }
}
