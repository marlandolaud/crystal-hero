package com.crystallistings.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.ListingSummary
import com.crystallistings.domain.ListingsView
import com.crystallistings.domain.Platform
import com.crystallistings.domain.postingPlatforms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The circles on a listing's card, one for each platform it is posted on, and the buttons that pick them. */
@RunWith(AndroidJUnit4::class)
// Real text widths, for what fits.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostedOnCirclesTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(vararg postedOn: Platform, title: String = "Quartz necklace", status: String = "On phone") {
        val summary = ListingSummary(title, id = "a1b2", meta = "Dec 20 · 5 photos, 1 video", status = status, postedOn = postedOn.toList())
        compose.setContent { CrystalTheme { ListingsScreen(ListingsView.Showing(listOf(summary)), onNewListing = {}) } }
    }

    private fun circles(said: String) = compose.onNodeWithContentDescription(said, useUnmergedTree = true)

    @Test
    fun aListingPostedNowhereHasNone() {
        show()

        compose.onNode(hasContentDescription("Posted on", substring = true), useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Dec 20 · 5 photos, 1 video").assertIsDisplayed()
    }

    @Test
    fun theyAreReadAsPlatformsNotLetters() {
        show(Platform.FacebookMarketplace, Platform.Mercari)

        circles("Posted on Facebook Marketplace and Mercari").assertIsDisplayed()
        // All the card says, as a screen reader hears it.
        val card = compose.onNodeWithText("Quartz necklace").fetchSemanticsNode().config
        assertEquals(listOf("Quartz necklace", "Dec 20 · 5 photos, 1 video", "On phone"), card[SemanticsProperties.Text].map { it.text })
        assertEquals(listOf("Posted on Facebook Marketplace and Mercari"), card[SemanticsProperties.ContentDescription])
    }

    @Test
    fun eachCircleShowsItsPlatformsLetterInOrder() {
        show(Platform.FacebookMarketplace, Platform.Depop, Platform.Mercari)

        val lefts = listOf("F", "D", "M").map { compose.onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot().left }
        assertEquals(lefts.sorted(), lefts)
    }

    @Test
    fun theButtonsStayWholeOnANarrowPhoneWithLargeText() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                Box(Modifier.width(280.dp)) { PostedOnRow(emptyList()) { _, _ -> } }
            }
        }

        val depop = compose.onNodeWithText("Depop").getUnclippedBoundsInRoot()
        val mercari = compose.onNodeWithText("Mercari").getUnclippedBoundsInRoot()
        assertTrue("Mercari is only ${mercari.width} wide", mercari.width > depop.width)
    }

    @Test
    fun aSoldListingKeepsItsCircle() {
        show(Platform.Depop, status = "Sold")

        assertEquals(18.dp, circles("Posted on Depop").assertIsDisplayed().getUnclippedBoundsInRoot().width)
    }

    @Test
    fun allThreeFitUnderALongTitle() {
        show(
            Platform.FacebookMarketplace, Platform.Depop, Platform.Mercari,
            title = "Raw amethyst cluster from Uruguay with calcite, deep purple, 340 grams", status = "Sold",
        )

        val all = circles("Posted on Facebook Marketplace, Depop and Mercari").assertIsDisplayed().getUnclippedBoundsInRoot()
        // Three of 18 and the two gaps of 4 between them: none squeezed.
        assertEquals(62.dp, all.width)
    }

    @Test
    fun eachPlatformHasItsOwnColourWithAWhiteLetterReadableOnIt() {
        val colours = postingPlatforms.map(::circleColor)

        assertEquals(3, colours.toSet().size)
        colours.forEach {
            val contrast = (Color.White.luminance() + 0.05f) / (it.luminance() + 0.05f)
            assertTrue("$it has a contrast of only $contrast", contrast >= 4.5f)
        }
    }
}
