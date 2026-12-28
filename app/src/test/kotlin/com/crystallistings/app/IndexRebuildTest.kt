package com.crystallistings.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.MadeFrom
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal
import java.util.concurrent.Executors

/** Integration: the folders are the source of truth, so a lost index comes back from them on start. */
@RunWith(AndroidJUnit4::class)
class IndexRebuildTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun listingsInFoldersShowEvenWhenTheIndexIsEmpty() {
        val filesDir = ApplicationProvider.getApplicationContext<Context>().filesDir
        val folder = File(filesDir, "Crystals/2026/2026-12-18_amethyst-cluster_e5f6").apply { mkdirs() }
        File(folder, "listing.json").writeText(
            """
            {
              "id": "e5f6",
              "title": "Amethyst cluster",
              "description": "",
              "price": null,
              "createdAt": "2026-12-18T12:00:00Z",
              "photos": ["01.jpg", "02.jpg"],
              "status": "draft"
            }
            """.trimIndent(),
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("Amethyst cluster")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Amethyst cluster").assertIsDisplayed()
            compose.onNodeWithText("Dec 18 · 2 photos").assertIsDisplayed()
        }
    }

    @Test
    fun anIndexFromAnOlderVersionOfTheAppIsRebuiltFromTheFolders() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // The index as version 1 of the app left it: no search table, and missing the listing below.
        context.openOrCreateDatabase("listing-index.db", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(
                "CREATE TABLE listings (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, " +
                    "price TEXT, createdAtEpochSecond INTEGER NOT NULL, photos TEXT NOT NULL, status TEXT NOT NULL)",
            )
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES (42, 'version 1')")
            db.version = 1
        }
        val folder = File(context.filesDir, "Crystals/2026/2026-12-18_amethyst-cluster_e5f6").apply { mkdirs() }
        File(folder, "listing.json").writeText(
            """
            {"id": "e5f6", "title": "Amethyst cluster", "description": "", "price": null,
             "createdAt": "2026-12-18T12:00:00Z", "photos": [], "status": "draft"}
            """.trimIndent(),
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("Amethyst cluster")).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun aRebuiltIndexHasEveryPurchaseEachListingUsesWhicheverWayItWasSaved() {
        val app = ApplicationProvider.getApplicationContext<CrystalApplication>()
        fun folder(name: String, json: String) =
            File(app.filesDir, "Crystals/2026/$name").apply { mkdirs() }.resolve("listing.json").writeText(json)
        folder(
            "2026-12-18_ring_e5f6",
            """{"id": "e5f6", "title": "Ring", "description": "", "price": null, "createdAt": "2026-12-18T12:00:00Z",
                "photos": [], "status": "draft", "purchase": "p1q2", "cost": 8.00}""",
        )
        folder(
            "2026-12-19_pendant_g7h8",
            """{"id": "g7h8", "title": "Pendant", "description": "", "price": null, "createdAt": "2026-12-19T12:00:00Z",
                "photos": [], "status": "draft", "otherCost": 1.00, "cost": 12.00, "purchases": [
                {"id": "p1q2", "quantity": 1, "pieceCost": 8.00}, {"id": "r3s4", "quantity": 2, "pieceCost": 1.50}]}""",
        )

        thread {
            app.listings.rebuildIndex()
            assertEquals(
                mapOf("p1q2" to listOf(MadeFrom("Pendant"), MadeFrom("Ring")), "r3s4" to listOf(MadeFrom("Pendant", 2))),
                app.listings.madeFrom(),
            )
            assertEquals(listOf(BigDecimal("12.00"), BigDecimal("8.00")), app.listings.all().sortedBy { it.title }.map { it.cost })
        }
    }

    /** Runs [work] off the main thread, as Room requires, and fails if it does. */
    private fun thread(work: () -> Unit) = Executors.newSingleThreadExecutor().submit(work).get()

    @Test
    fun anOpenedListingShowsItsOwnStatus() {
        val filesDir = ApplicationProvider.getApplicationContext<Context>().filesDir
        val folder = File(filesDir, "Crystals/2026/2026-12-15_rose-quartz-tower_r0s3").apply { mkdirs() }
        File(folder, "listing.json").writeText(
            """
            {"id": "r0s3", "title": "Rose quartz tower", "description": "", "price": 40,
             "createdAt": "2026-12-15T12:00:00Z", "photos": [], "status": "uploaded"}
            """.trimIndent(),
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("Rose quartz tower")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Rose quartz tower").performClick()
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("Save")).fetchSemanticsNodes().isNotEmpty() }

            compose.onNodeWithText("On share").assertIsDisplayed()
            compose.onNodeWithText("On phone").assertDoesNotExist()
        }
    }

    @Test
    fun aListingWhoseFolderIsGoneClosesBackToListings() {
        val filesDir = ApplicationProvider.getApplicationContext<Context>().filesDir
        val folder = File(filesDir, "Crystals/2026/2026-12-15_citrine-point_c1t1").apply { mkdirs() }
        File(folder, "listing.json").writeText(
            """
            {"id": "c1t1", "title": "Citrine point", "description": "", "price": null,
             "createdAt": "2026-12-15T12:00:00Z", "photos": [], "status": "draft"}
            """.trimIndent(),
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("Citrine point")).fetchSemanticsNodes().isNotEmpty() }
            folder.deleteRecursively()
            compose.onNodeWithText("Citrine point").performClick()

            compose.waitUntil(5_000) { compose.onAllNodes(hasText("New listing")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("New listing").assertIsDisplayed()
        }
    }
}
