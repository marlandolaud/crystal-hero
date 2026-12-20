package com.crystallistings.app.listing

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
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
)

@Dao
interface ListingDao {
    @Query("SELECT * FROM listings")
    fun all(): List<ListingRow>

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

@Database(entities = [ListingRow::class], version = 1, exportSchema = false)
abstract class ListingDatabase : RoomDatabase() {
    abstract fun listings(): ListingDao
}

/** The domain's listing index, kept in Room. */
class RoomListingIndex(private val dao: ListingDao) : ListingIndex {
    override fun put(listing: Listing) = dao.put(listing.toRow())

    override fun all(): List<Listing> = dao.all().map { it.toListing() }

    override fun replaceAll(listings: List<Listing>) = dao.replaceAll(listings.map { it.toRow() })
}

private fun Listing.toRow() = ListingRow(
    id = id,
    title = title,
    description = description,
    price = price?.toPlainString(),
    createdAtEpochSecond = createdAt.epochSecond,
    photos = photos.joinToString("\n"),
    status = status.json,
)

private fun ListingRow.toListing() = Listing(
    id = id,
    title = title,
    description = description,
    price = price?.toBigDecimal(),
    createdAt = Instant.ofEpochSecond(createdAtEpochSecond),
    photos = if (photos.isEmpty()) emptyList() else photos.split("\n"),
    status = ListingStatus.fromJson(status),
)
