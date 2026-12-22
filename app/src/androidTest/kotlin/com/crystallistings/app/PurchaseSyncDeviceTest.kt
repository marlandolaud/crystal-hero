package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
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
import androidx.work.WorkManager
import com.crystallistings.app.settings.encryptedPrefs
import com.crystallistings.domain.SambaSettings
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/**
 * UI test on a device or emulator: a bulk purchase logged on Money goes to the share (kept in memory here) with the
 * real WorkManager, and Rebuild from share brings one back to Money.
 */
@RunWith(AndroidJUnit4::class)
class PurchaseSyncDeviceTest {

    private val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
    private val purchases = File(app.filesDir, "Purchases")
    private val remote = MemoryShare()
    private val realRemoteFiles = app.remoteFiles

    /** No purchases on the phone, and a share set up (kept in memory). App data survives reinstalls. */
    private val sharedPhone = object : ExternalResource() {
        override fun before() {
            clear()
            app.settings.samba = SambaSettings("192.168.1.20", "media", "Crystals", "crystal", "secret")
            app.remoteFiles = { remote }
        }

        override fun after() {
            app.remoteFiles = realRemoteFiles
            clear()
        }

        private fun clear() {
            WorkManager.getInstance(app).cancelAllWork().result.get()
            WorkManager.getInstance(app).pruneWork().result.get()
            app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
            encryptedPrefs(app).edit().clear().commit()
            purchases.deleteRecursively()
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(sharedPhone).around(compose)

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun type(label: String, text: String) =
        compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo().performClick().performTextInput(text)

    @Test
    fun aLoggedPurchaseLandsInPurchasesOnTheShare() {
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor(hasText("No purchases yet", substring = true))
        compose.onNodeWithText("Add purchase").performClick()
        waitFor(hasText("Item cost"))
        type("Name", "Amethyst clusters")
        type("Item cost", "60")
        type("Pieces", "5")
        compose.onNodeWithText("Save").performClick()
        waitFor(hasText("Amethyst clusters, 5 pcs"))

        compose.waitUntil(30_000) { remote.files.keys.any { it.startsWith("Purchases/") && it.endsWith("/purchase.json") } }
        val json = remote.files.entries.single { it.key.endsWith("/purchase.json") }
        assertTrue(json.key, json.key.contains("_amethyst-clusters_"))
        assertTrue(json.value.decodeToString().contains("\"name\": \"Amethyst clusters\""))
    }

    @Test
    fun rebuildFromShareBringsAPurchaseBackToMoney() {
        remote.files["Purchases/2026-11-28_agate-slices_p1q2/purchase.json"] =
            """
            {"id": "p1q2", "name": "Agate slices", "date": "2026-11-28", "supplier": "ebay", "itemCost": 60,
             "shipping": 0, "duties": 0, "salesTax": 0, "pieces": 12, "notes": "",
             "costPerPieceOverride": null, "receipt": null, "createdAt": "2026-11-28T20:00:00Z"}
            """.trimIndent().encodeToByteArray()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Rebuild from share").performScrollTo().performClick()

        waitFor(hasText("Added 1 purchase from the share"))
        compose.onNodeWithContentDescription("Back to listings").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Money and profit").performClick()
        waitFor(hasText("Agate slices, 12 pcs"))
    }
}
