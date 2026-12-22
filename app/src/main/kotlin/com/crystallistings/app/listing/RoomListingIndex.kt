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
import java.time.Instant
import java.util.Locale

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
    /** The bulk purchase it came from; null when it isn't from one. */
    val purchaseId: String? = null,
    /** Exact decimal text of what it cost her, e.g. "8.00"; null when there is no cost. */
    val cost: String? = null,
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

    @Transaction
    fun replaceAll(rows: List<ListingRow>) {
        clear()
        rows.forEach { put(it) }
    }
}

@Database(entities = [ListingRow::class, ListingFtsRow::class], version = 3, exportSchema = false)
abstract class ListingDatabase : RoomDatabase() {
    abstract fun listings(): ListingDao
}

/** The domain's listing index, kept in Room. */
class RoomListingIndex(private val dao: ListingDao) : ListingIndex {
    override fun put(listing: Listing) = dao.put(listing.toRow())

    override fun all(): List<Listing> = dao.all().map { it.toListing() }

    override fun search(text: String): List<Listing> {
        val words = text.lowercase(Locale.ROOT).split(notWordCharacters).filter { it.isNotEmpty() }
        if (words.isEmpty()) return all()
        // Each word as a prefix (quar* finds quartz while she types), all of them needed. Only letters and
        // digits get this far, so nothing she types is taken as FTS syntax; lowercase, so not as OR, AND, NOT.
        return dao.search(words.joinToString(" ") { "$it*" }).map { it.toListing() }
    }

    override fun replaceAll(listings: List<Listing>) = dao.replaceAll(listings.map { it.toRow() })
}

private val notWordCharacters = Regex("[^\\p{L}\\p{N}]+")

private fun Listing.toRow() = ListingRow(
    id = id,
    title = title,
    description = description,
    price = price?.toPlainString(),
    createdAtEpochSecond = createdAt.epochSecond,
    photos = photos.joinToString("\n"),
    status = status.json,
    purchaseId = purchaseId,
    cost = cost?.toPlainString(),
)

private fun ListingRow.toListing() = Listing(
    id = id,
    title = title,
    description = description,
    price = price?.toBigDecimal(),
    createdAt = Instant.ofEpochSecond(createdAtEpochSecond),
    photos = if (photos.isEmpty()) emptyList() else photos.split("\n"),
    status = ListingStatus.fromJson(status),
    purchaseId = purchaseId,
    cost = cost?.toBigDecimal(),
)
