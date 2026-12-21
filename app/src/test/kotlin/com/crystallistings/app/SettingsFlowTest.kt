package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.app.settings.SettingsStore
import com.crystallistings.domain.ConnectionResult
import com.crystallistings.domain.SambaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integration: the Settings screen through the real app and SharedPreferences, with a fake share. Plain preferences
 * stand in for the encrypted ones: Robolectric has no Android Keystore.
 */
@RunWith(AndroidJUnit4::class)
class SettingsFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as CrystalApplication
    private val share = FakeShare()

    private val saved = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")

    @Before
    fun useFakes() {
        app.secretPrefsFactory = { it.getSharedPreferences("test-secrets", Context.MODE_PRIVATE) }
        app.sambaShare = share
    }

    /** The settings as a fresh start of the app would read them. */
    private fun storeAfterRestart() = SettingsStore(
        app.getSharedPreferences("settings", Context.MODE_PRIVATE),
        app.getSharedPreferences("test-secrets", Context.MODE_PRIVATE),
    )

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text)
    }

    private fun field(label: String) = compose.onNode(hasText(label) and hasSetTextAction())

    private fun openSettings() {
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Test connection")
    }

    private fun testConnection(): SemanticsNodeInteraction = compose.onNodeWithText("Test connection").performClick()

    @Test
    fun settingsOpenFromListingsBlankWithTheFolderSuggested() {
        openSettings()

        field("Server").assertTextContains("", substring = true)
        field("Folder").assertTextContains("Crystals")
        compose.onNodeWithText("Remove from phone after upload").performScrollTo().assertIsOff()
        compose.onNodeWithText("Upload only on home Wi-Fi").performScrollTo().assertIsOn()
    }

    @Test
    fun whatSheTypesIsKeptForNextTime() {
        openSettings()

        field("Server").performTextInput("192.168.1.20")
        field("Share").performTextInput("media")
        field("Username").performTextInput("crystal")
        field("Password").performTextInput("secret")
        compose.waitForIdle()

        assertEquals(saved, storeAfterRestart().samba)
    }

    @Test
    fun savedSettingsAreShownAgainAfterARestart() {
        storeAfterRestart().samba = saved.copy(folder = "Gemstones")

        openSettings()

        field("Server").assertTextContains("192.168.1.20")
        field("Share").assertTextContains("media")
        field("Folder").assertTextContains("Gemstones")
        field("Username").assertTextContains("crystal")
    }

    @Test
    fun thePasswordIsMasked() {
        storeAfterRestart().samba = saved

        openSettings()

        field("Password").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        assertTrue(compose.onAllNodes(hasText("secret", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theSwitchesAreKeptForNextTime() {
        openSettings()

        compose.onNodeWithText("Remove from phone after upload").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("Upload only on home Wi-Fi").performScrollTo().performClick().assertIsOff()

        assertTrue(storeAfterRestart().removeAfterUpload)
        assertFalse(storeAfterRestart().homeWifiOnly)
    }

    @Test
    fun testConnectionTriesWhatIsOnScreenAndSaysConnected() {
        storeAfterRestart().samba = saved
        openSettings()

        testConnection()

        waitFor("Connected").assertIsDisplayed()
        assertEquals(listOf(saved), share.tested)
    }

    @Test
    fun aWrongPasswordIsSaidInPlainWords() {
        storeAfterRestart().samba = saved
        share.result = ConnectionResult.WrongPassword
        openSettings()

        testConnection()

        waitFor("Wrong username or password").assertIsDisplayed()
    }

    @Test
    fun aMissingServerIsSaidInPlainWords() {
        storeAfterRestart().samba = saved
        share.result = ConnectionResult.ServerNotFound
        openSettings()

        testConnection()

        waitFor(ConnectionResult.ServerNotFound.message).assertIsDisplayed()
    }

    @Test
    fun aMissingShareOrFolderIsSaidInPlainWords() {
        storeAfterRestart().samba = saved
        share.result = ConnectionResult.ShareNotFound
        openSettings()
        testConnection()
        waitFor("Share not found on the server").assertIsDisplayed()

        share.result = ConnectionResult.FolderNotFound
        testConnection()

        waitFor("Folder not found on the share").assertIsDisplayed()
    }

    @Test
    fun withNoServerTypedSheIsAskedForOne() {
        openSettings()

        testConnection()

        waitFor("Enter the server").assertIsDisplayed()
        assertEquals(emptyList<SambaSettings>(), share.tested)
    }

    @Test
    fun whileTestingItSaysSoAndCantBeTappedAgain() {
        storeAfterRestart().samba = saved
        share.hold()
        openSettings()

        testConnection()

        waitFor("Testing…").assertIsDisplayed()
        compose.onNodeWithText("Test connection").assertIsNotEnabled()
        share.release()
        waitFor("Connected").assertIsDisplayed()
        compose.onNodeWithText("Test connection").assertIsEnabled()
        assertEquals(1, share.tested.size)
    }

    @Test
    fun changingASettingClearsTheLastResult() {
        storeAfterRestart().samba = saved
        openSettings()
        testConnection()
        waitFor("Connected")

        field("Server").performTextReplacement("192.168.1.21")

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Connected")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aResultForOldSettingsIsntShownForNewOnes() {
        storeAfterRestart().samba = saved
        share.hold()
        openSettings()
        testConnection()
        waitFor("Testing…")

        field("Server").performTextReplacement("192.168.1.21")
        share.release()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Testing…")).fetchSemanticsNodes().isEmpty() }

        assertTrue(compose.onAllNodes(hasText("Connected")).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Test connection").assertIsEnabled()
    }

    @Test
    fun backReturnsToListings() {
        openSettings()

        compose.onNodeWithContentDescription("Back to listings").performClick()

        waitFor("No listings yet").assertIsDisplayed()
    }
}
