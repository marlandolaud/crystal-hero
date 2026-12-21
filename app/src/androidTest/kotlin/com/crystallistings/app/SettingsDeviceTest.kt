package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.settings.encryptedPrefs
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** UI test on a real device: the Settings screen, with the password in the real encrypted preferences. */
@RunWith(AndroidJUnit4::class)
class SettingsDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Each test starts and ends with nothing set: app data survives reinstalls, so earlier runs could leave some. */
    @Before
    @After
    fun forgetSettings() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        encryptedPrefs(context).edit().clear().commit()
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    @Test
    fun thePasswordIsMaskedOnScreenAndEncryptedOnThePhone() {
        compose.onNodeWithContentDescription("Settings").performClick()
        field("Password").performTextInput("crystal-secret")
        compose.waitForIdle()

        field("Password").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        assertTrue(compose.onAllNodes(hasText("crystal-secret", substring = true)).fetchSemanticsNodes().isEmpty())
        // Read back through the encrypted preferences, but not to be found in any preferences file as typed.
        compose.waitUntil(5_000) { encryptedPrefs(context).getString("password", null) == "crystal-secret" }
        val files = File(context.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
        assertFalse(files.any { it.readText().contains("crystal-secret") })
    }

    @Test
    fun testConnectionWithNoServerAsksForOne() {
        compose.onNodeWithContentDescription("Settings").performClick()
        field("Server").assertIsDisplayed()

        compose.onNodeWithText("Test connection").performClick()

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Enter the server")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aSwitchTurnsOnWhenTapped() {
        compose.onNodeWithContentDescription("Settings").performClick()

        compose.onNodeWithText("Remove from phone after upload").performScrollTo().performClick().assertIsOn()

        assertEquals(true, context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("remove_after_upload", false))
    }
}
