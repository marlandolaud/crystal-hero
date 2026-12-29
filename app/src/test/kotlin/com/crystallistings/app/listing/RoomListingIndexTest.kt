package com.crystallistings.app.listing

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.Platform
import com.crystallistings.domain.Sale
import com.crystallistings.domain.UsedPurchase
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Instant
import kotlin.system.measureTimeMillis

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
    fun keepsTheBulkPurchaseAListingIsFromAndItsCostExactly() {
        val linked = quartz.copy(purchases = listOf(UsedPurchase("p1q2", 1, BigDecimal("8.00"))))
        val typed = citrine.copy(otherCost = BigDecimal("6.5"))
        index.put(linked)
        index.put(typed)

        assertEquals(setOf(linked, typed), index.all().toSet())
    }

    @Test
    fun keepsEveryPurchaseAListingUsesInOrderWithQuantitiesAndPieceCosts() {
        val several = quartz.copy(
            purchases = listOf(
                UsedPurchase("p1q2", 6, BigDecimal("8.00")),
                UsedPurchase("from another phone", 1, null),
                UsedPurchase("c3d4", 100, BigDecimal("0.2")),
            ),
            otherCost = BigDecimal("1.50"),
        )
        index.replaceAll(listOf(several, citrine))

        assertEquals(setOf(several, citrine), index.all().toSet())
        assertEquals(listOf(several), index.search("quartz"))
    }

    @Test
    fun keepsASaleExactly() {
        val sale = Sale(
            date = LocalDate.parse("2026-12-20"),
            platform = Platform.FacebookMarketplace,
            price = BigDecimal("24.00"),
            shippingCharged = BigDecimal("5.5"),
            fees = BigDecimal("3.10"),
            shippingPaid = BigDecimal.ZERO,
        )
        val sold = quartz.copy(sale = sale)
        index.put(sold)
        index.put(citrine)

        assertEquals(setOf(sold, citrine), index.all().toSet())
    }

    @Test
    fun keepsWhereAListingIsPostedInOrder() {
        val everywhere = quartz.copy(postedOn = listOf(Platform.FacebookMarketplace, Platform.Depop, Platform.Mercari))
        val one = citrine.copy(postedOn = listOf(Platform.Mercari))
        val nowhere = quartz.copy(id = "e5f6")
        index.replaceAll(listOf(everywhere, one, nowhere))

        assertEquals(setOf(everywhere, one, nowhere), index.all().toSet())
        assertEquals(listOf(one), index.search("citrine"))
    }

    @Test
    fun removingAListingTakesOnlyItOut() {
        index.put(quartz)
        index.put(citrine)

        index.remove(quartz.id)
        index.remove("zzzz")

        assertEquals(listOf(citrine), index.all())
        assertEquals(emptyList<Listing>(), index.search("quartz"))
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

    private val pendant = Listing(
        id = "e5f6",
        title = "Silver pendant",
        description = "Rose QUARTZ heart",
        price = null,
        createdAt = Instant.parse("2026-12-05T09:00:00Z"),
        photos = emptyList(),
        status = ListingStatus.Draft,
    )

    private fun found(text: String) = index.search(text).map { it.id }.toSet()

    @Test
    fun searchFindsAWordInTheTitleOrDescriptionWhateverItsCase() {
        listOf(quartz, citrine, pendant).forEach(index::put)

        assertEquals(setOf("a1b2", "e5f6"), found("Quartz"))
        assertEquals(setOf("a1b2"), found("SILVER CHAIN"))
    }

    @Test
    fun searchFindsAWordFromItsFirstLettersSoResultsComeWhileTyping() {
        listOf(quartz, citrine, pendant).forEach(index::put)

        assertEquals(setOf("a1b2", "e5f6"), found("qua"))
    }

    @Test
    fun searchNeedsEveryWord() {
        listOf(quartz, citrine, pendant).forEach(index::put)

        assertEquals(setOf("e5f6"), found("rose quartz"))
    }

    @Test
    fun searchWithNoWordsFindsEveryListing() {
        listOf(quartz, citrine).forEach(index::put)

        assertEquals(setOf("a1b2", "c3d4"), found(""))
        assertEquals(setOf("a1b2", "c3d4"), found("  \"-* "))
    }

    @Test
    fun punctuationAndSearchOperatorsAreTakenAsPlainWords() {
        listOf(quartz, citrine, pendant).forEach(index::put)

        assertEquals(setOf("a1b2"), found("\"quartz necklace"))
        assertEquals(setOf("e5f6"), found("rose-quartz"))
        assertEquals(emptySet<String>(), found("citrine OR quartz"))
        assertEquals(emptySet<String>(), found("quartz NOT chain"))
        assertEquals(setOf("c3d4"), found("citrine*"))
        assertEquals(emptySet<String>(), found("title:quartz"))
    }

    @Test
    fun searchFindsAChangedListingByItsNewWordsOnly() {
        index.put(quartz)
        index.put(quartz.copy(title = "Amethyst necklace", description = ""))

        assertEquals(emptySet<String>(), found("quartz"))
        assertEquals(setOf("a1b2"), found("amethyst"))
    }

    @Test
    fun searchForgetsListingsTheIndexNoLongerHas() {
        index.put(quartz)

        index.replaceAll(listOf(citrine))

        assertEquals(emptySet<String>(), found("quartz"))
        assertEquals(setOf("c3d4"), found("citrine"))
    }

    @Test
    fun searchStaysFastWithAThousandListings() {
        val stones = listOf("Amethyst", "Citrine", "Labradorite", "Obsidian", "Rose quartz", "Fluorite", "Jade", "Tourmaline")
        val shapes = listOf("necklace", "point", "tower", "palm stone", "cluster", "bracelet", "sphere")
        index.replaceAll(
            (0 until 1_000).map { n ->
                quartz.copy(
                    id = "id$n",
                    title = "${stones[n % stones.size]} ${shapes[n % shapes.size]} $n",
                    description = "Hand-picked ${stones[(n + 3) % stones.size].lowercase()} piece, lot $n, polished and cleaned",
                )
            },
        )
        index.search("quartz") // warm up

        val slowest = (1..5).maxOf { measureTimeMillis { index.search("quartz") } }

        assertEquals(250, index.search("quartz").size)
        assertTrue("Slowest search took $slowest ms", slowest < 100)
    }
}
