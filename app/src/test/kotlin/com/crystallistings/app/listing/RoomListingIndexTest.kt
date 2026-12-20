package com.crystallistings.app.listing

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Instant

/** Integration: the Room index against a real (in-memory) SQLite database. */
@RunWith(AndroidJUnit4::class)
class RoomListingIndexTest {

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ListingDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val index = RoomListingIndex(db.listings())

    private val quartz = Listing(
        id = "a1b2",
        title = "Quartz necklace",
        description = "Clear quartz point\non a silver chain",
        price = BigDecimal("24.50"),
        createdAt = Instant.parse("2026-12-20T15:30:07Z"),
        photos = listOf("01.jpg", "02.jpg"),
        status = ListingStatus.Draft,
    )
    private val citrine = Listing(
        id = "c3d4",
        title = "Citrine point",
        description = "",
        price = null,
        createdAt = Instant.parse("2026-12-11T09:00:00Z"),
        photos = emptyList(),
        status = ListingStatus.Uploaded,
    )

    @After
    fun close() = db.close()

    @Test
    fun startsEmpty() {
        assertEquals(emptyList<Listing>(), index.all())
    }

    @Test
    fun keepsEveryFieldOfAListingExactly() {
        index.put(quartz)
        index.put(citrine)

        assertEquals(setOf(quartz, citrine), index.all().toSet())
    }

    @Test
    fun puttingAListingAgainReplacesIt() {
        index.put(quartz)
        index.put(quartz.copy(title = "Rose quartz necklace", price = null))

        assertEquals(listOf(quartz.copy(title = "Rose quartz necklace", price = null)), index.all())
    }

    @Test
    fun replaceAllLeavesOnlyTheGivenListings() {
        index.put(quartz)

        index.replaceAll(listOf(citrine))

        assertEquals(listOf(citrine), index.all())
    }
}
