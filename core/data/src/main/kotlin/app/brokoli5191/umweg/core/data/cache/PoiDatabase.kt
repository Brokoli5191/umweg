package app.brokoli5191.umweg.core.data.cache

import android.content.Context
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver

/**
 * The place cache (docs/SPEC.md, section 4: places for seven days, routes never). Rows are
 * keyed by the source and the language order they were fetched for.
 */
@Database(
    entities = [PlaceRow::class, TreeRow::class, CoverageRow::class, DetailRow::class],
    // A cache: a new version simply starts empty. 2: rows from before the bundling of stones
    // (no group, no inscription) are dropped once instead of serving for up to seven days.
    // 3: parks from before 1.2.0 have no ground, so no park could be found closed or kept as a
    // stop for up to seven days; and parks are read by the bounds of their ground.
    version = 3,
    exportSchema = false,
)
abstract class PoiDatabase : RoomDatabase() {
    internal abstract fun dao(): PoiDao

    companion object {
        fun open(context: Context): PoiDatabase =
            Room.databaseBuilder(context, PoiDatabase::class.java, "places.db")
                .setDriver(AndroidSQLiteDriver())
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}

/**
 * A place, stored as JSON with its position for the box queries. A park with its ground
 * ([app.brokoli5191.umweg.core.wander.poi.Poi.park]) has the bounds of that ground too: it is
 * read for every box its ground meets, also where its position lies outside.
 */
@Entity(
    tableName = "places",
    primaryKeys = ["cacheKey", "id"],
    indices = [Index("cacheKey", "lat", "lon"), Index("cacheKey", "north")],
)
internal data class PlaceRow(
    val cacheKey: String,
    val id: String,
    val lat: Double,
    val lon: Double,
    val payload: String,
    val fetchedAt: Long,
    val south: Double? = null,
    val west: Double? = null,
    val north: Double? = null,
    val east: Double? = null,
)

@Entity(tableName = "trees", primaryKeys = ["cacheKey", "id"], indices = [Index("cacheKey", "lat", "lon")])
internal data class TreeRow(
    val cacheKey: String,
    val id: String,
    val lat: Double,
    val lon: Double,
    val species: String?,
    val fetchedAt: Long,
)

/** A grid cell (see [Cells]) whose contents were fetched from a source at [fetchedAt]. */
@Entity(tableName = "coverage", primaryKeys = ["cacheKey", "cell"])
internal data class CoverageRow(val cacheKey: String, val cell: Long, val fetchedAt: Long)

/** A place as completed for the detail sheet (extract, image license). */
@Entity(tableName = "details")
internal data class DetailRow(@PrimaryKey val id: String, val payload: String, val fetchedAt: Long)

@Dao
internal abstract class PoiDao {
    @Query("SELECT cell FROM coverage WHERE cacheKey = :key AND fetchedAt >= :freshSince AND cell IN (:cells)")
    abstract suspend fun freshCells(key: String, cells: List<Long>, freshSince: Long): List<Long>

    @Query("SELECT payload FROM places WHERE cacheKey = :key AND lat BETWEEN :south AND :north AND lon BETWEEN :west AND :east")
    abstract suspend fun places(key: String, south: Double, west: Double, north: Double, east: Double): List<String>

    /** The parks of [key] whose ground's bounds meet the box, wherever their position lies. */
    @Query("SELECT payload FROM places WHERE cacheKey = :key AND north >= :south AND south <= :north AND east >= :west AND west <= :east")
    abstract suspend fun parks(key: String, south: Double, west: Double, north: Double, east: Double): List<String>

    @Query("SELECT * FROM trees WHERE cacheKey = :key AND lat BETWEEN :south AND :north AND lon BETWEEN :west AND :east")
    abstract suspend fun trees(key: String, south: Double, west: Double, north: Double, east: Double): List<TreeRow>

    /** How many places and trees of [key] the cache holds in the box, fresh or not. */
    @Query(
        "SELECT (SELECT COUNT(*) FROM places WHERE cacheKey = :key AND lat BETWEEN :south AND :north AND lon BETWEEN :west AND :east) + " +
            "(SELECT COUNT(*) FROM trees WHERE cacheKey = :key AND lat BETWEEN :south AND :north AND lon BETWEEN :west AND :east)",
    )
    abstract suspend fun count(key: String, south: Double, west: Double, north: Double, east: Double): Int

    @Query("SELECT payload FROM details WHERE id = :id AND fetchedAt >= :freshSince")
    abstract suspend fun detail(id: String, freshSince: Long): String?

    @Upsert
    abstract suspend fun upsertDetail(row: DetailRow)

    /** Replaces what is cached for [key] inside the box with a fresh answer and marks [cells] as fetched. */
    @Transaction
    open suspend fun replace(
        key: String,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        places: List<PlaceRow>,
        trees: List<TreeRow>,
        cells: List<CoverageRow>,
    ) {
        deletePlaces(key, south, west, north, east)
        deleteTrees(key, south, west, north, east)
        upsertPlaces(places)
        upsertTrees(trees)
        upsertCoverage(cells)
    }

    /** Everything cached for [key] is replaced (a static file). */
    @Transaction
    open suspend fun replaceAll(key: String, places: List<PlaceRow>, trees: List<TreeRow>, cell: CoverageRow) {
        deleteAllPlaces(key)
        deleteAllTrees(key)
        deleteCoverage(key)
        upsertPlaces(places)
        upsertTrees(trees)
        upsertCoverage(listOf(cell))
    }

    /** Drops what is older than [before]. */
    @Transaction
    open suspend fun purge(before: Long) {
        purgePlaces(before)
        purgeTrees(before)
        purgeCoverage(before)
        purgeDetails(before)
    }

    @Query("DELETE FROM places WHERE cacheKey = :key AND lat BETWEEN :south AND :north AND lon BETWEEN :west AND :east")
    protected abstract suspend fun deletePlaces(key: String, south: Double, west: Double, north: Double, east: Double)

    @Query("DELETE FROM trees WHERE cacheKey = :key AND lat BETWEEN :south AND :north AND lon BETWEEN :west AND :east")
    protected abstract suspend fun deleteTrees(key: String, south: Double, west: Double, north: Double, east: Double)

    @Query("DELETE FROM places WHERE cacheKey = :key")
    protected abstract suspend fun deleteAllPlaces(key: String)

    @Query("DELETE FROM trees WHERE cacheKey = :key")
    protected abstract suspend fun deleteAllTrees(key: String)

    @Query("DELETE FROM coverage WHERE cacheKey = :key")
    protected abstract suspend fun deleteCoverage(key: String)

    @Upsert
    protected abstract suspend fun upsertPlaces(rows: List<PlaceRow>)

    @Upsert
    protected abstract suspend fun upsertTrees(rows: List<TreeRow>)

    @Upsert
    protected abstract suspend fun upsertCoverage(rows: List<CoverageRow>)

    @Query("DELETE FROM places WHERE fetchedAt < :before")
    protected abstract suspend fun purgePlaces(before: Long)

    @Query("DELETE FROM trees WHERE fetchedAt < :before")
    protected abstract suspend fun purgeTrees(before: Long)

    @Query("DELETE FROM coverage WHERE fetchedAt < :before")
    protected abstract suspend fun purgeCoverage(before: Long)

    @Query("DELETE FROM details WHERE fetchedAt < :before")
    protected abstract suspend fun purgeDetails(before: Long)
}
