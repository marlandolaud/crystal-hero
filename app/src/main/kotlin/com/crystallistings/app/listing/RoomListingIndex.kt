package com.crystallistings.app.listing

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.crystallistings.domain.Listing
import com.crystallistings.domain.ListingIndex
import com.crystallistings.domain.ListingStatus
import com.crystallistings.domain.Platform
import com.crystallistings.domain.Sale
import com.crystallistings.domain.UsedPurchase
import com.crystallistings.domain.searchWords
import java.time.LocalDate
import java.time.Instant

/** One row of the index: a copy of a listing's listing.json. */
@Entity(tableName = "listings")
data class ListingRow(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    /** Exact decimal text, e.g. "24.50"; null when there is no price. */
    val price: String?,
    val createdAtEpochSecond: Long,
    /** Photo file names in display order, one per line. */
    val photos: String,
    val status: String,
    /** The bulk purchases it uses, one per line: how many pieces, the piece cost (empty if unknown), then the id. */
    val purchases: String = "",
    /** Exact decimal text of what it cost her beyond them, e.g. "8.00"; null when nothing. */
    val otherCost: String? = null,
    /** The day it sold, year first; null while unsold, as are the other sale columns. */
    val saleDate: String? = null,
    /** Its sale's platform as listing.json spells it, e.g. "depop". */
    val salePlatform: String? = null,
    /** Exact decimal text of the sale's amounts, e.g. "24.00". */
    val salePrice: String? = null,
    val saleShippingCharged: String? = null,
    val saleFees: String? = null,
    val saleShippingPaid: String? = null,
    /** The platforms it is posted on as listing.json spells them, one per line. */
    val postedOn: String = "",
)

/** Full-text search over the listings' titles and descriptions; Room keeps it in step with [ListingRow]. */
@Fts4(contentEntity = ListingRow::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "listings_fts")
data class ListingFtsRow(val title: String, val description: String)

@Dao
interface ListingDao {
    @Query("SELECT * FROM listings")
    fun all(): List<ListingRow>

    /** The listings whose words [match] (FTS4 query syntax) finds. */
    @Query("SELECT listings.* FROM listings JOIN listings_fts ON listings.rowid = listings_fts.rowid WHERE listings_fts MATCH :match")
    fun search(match: String): List<ListingRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun put(row: ListingRow)

    @Query("DELETE FROM listings")
    fun clear()

    @Query("DELETE FROM listings WHERE id = :id")
    fun remove(id: String)

    @Transaction
    fun replaceAll(rows: List<ListingRow>) {
        clear()
        rows.forEach { put(it) }
    }
}

@Database(entities = [ListingRow::class, ListingFtsRow::class], version = 6, exportSchema = false)
abstract class ListingDatabase : RoomDatabase() {
    abstract fun listings(): ListingDao
}

/** The domain's listing index, kept in Room. */
class RoomListingIndex(private val dao: ListingDao) : ListingIndex {
    override fun put(listing: Listing) = dao.put(listing.toRow())

    override fun all(): List<Listing> = dao.all().map { it.toListing() }

    override fun search(text: String): List<Listing> {
        val words = searchWords(text)
        if (words.isEmpty()) return all()
        // Each word as a prefix (quar* finds quartz while she types), all of them needed. Only letters and
        // digits get this far, so nothing she types is taken as FTS syntax; lowercase, so not as OR, AND, NOT.
        return dao.search(words.joinToString(" ") { "$it*" }).map { it.toListing() }
    }

    override fun replaceAll(listings: List<Listing>) = dao.replaceAll(listings.map { it.toRow() })

    override fun remove(id: String) = dao.remove(id)
}

private fun Listing.toRow() = ListingRow(
    id = id,
    title = title,
    description = description,
    price = price?.toPlainString(),
    createdAtEpochSecond = createdAt.epochSecond,
    photos = photos.joinToString("\n"),
    status = status.json,
    purchases = purchases.joinToString("\n") { "${it.quantity} ${it.pieceCost?.toPlainString().orEmpty()} ${it.id}" },
    otherCost = otherCost?.toPlainString(),
    saleDate = sale?.date?.toString(),
    salePlatform = sale?.platform?.json,
    salePrice = sale?.price?.toPlainString(),
    saleShippingCharged = sale?.shippingCharged?.toPlainString(),
    saleFees = sale?.fees?.toPlainString(),
    saleShippingPaid = sale?.shippingPaid?.toPlainString(),
    postedOn = postedOn.joinToString("\n") { it.json },
)

/** One [line] of [ListingRow.purchases]. The id is last, so nothing in it is taken for the rest. */
private fun usedPurchase(line: String): UsedPurchase {
    val (quantity, pieceCost, id) = line.split(" ", limit = 3)
    return UsedPurchase(id, quantity.toInt(), pieceCost.ifEmpty { null }?.toBigDecimal())
}

private fun ListingRow.toListing() = Listing(
    id = id,
    title = title,
    description = description,
    price = price?.toBigDecimal(),
    createdAt = Instant.ofEpochSecond(createdAtEpochSecond),
    photos = if (photos.isEmpty()) emptyList() else photos.split("\n"),
    status = ListingStatus.fromJson(status),
    purchases = if (purchases.isEmpty()) emptyList() else purchases.split("\n").map(::usedPurchase),
    otherCost = otherCost?.toBigDecimal(),
    sale = saleDate?.let { date ->
        Sale(
            date = LocalDate.parse(date),
            platform = Platform.fromJson(checkNotNull(salePlatform)),
            price = checkNotNull(salePrice).toBigDecimal(),
            shippingCharged = checkNotNull(saleShippingCharged).toBigDecimal(),
            fees = checkNotNull(saleFees).toBigDecimal(),
            shippingPaid = checkNotNull(saleShippingPaid).toBigDecimal(),
        )
    },
    postedOn = if (postedOn.isEmpty()) emptyList() else postedOn.split("\n").map(Platform::fromJson),
)
