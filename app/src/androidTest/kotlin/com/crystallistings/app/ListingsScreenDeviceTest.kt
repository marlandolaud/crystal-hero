package com.crystallistings.app

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI test on a real device or emulator. */
@RunWith(AndroidJUnit4::class)
class ListingsScreenDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchesToTheEmptyListingsScreen() {
        compose.onNodeWithText("Listings").assertIsDisplayed()
        compose.onNodeWithText("No listings yet").assertIsDisplayed()
        compose.onNodeWithText("New listing").assertIsDisplayed().assertHasClickAction()
    }
}
