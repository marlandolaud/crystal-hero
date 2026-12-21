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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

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
