package app.brokoli5191.umweg.core.data.visit

import android.content.Context
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.brokoli5191.umweg.core.wander.poi.Poi
import kotlin.time.Duration.Companion.days

/**
 * The places walked past lately, for the novelty in the scoring (docs/SPEC.md, section 5,
 * step 4). They stay on the device.
 */
interface VisitLog {
    /** Remembers [places] as walked past now. */
    suspend fun record(places: List<Poi>)

    /** The places walked past in the last [Visits.REMEMBERED] days. */
    suspend fun recent(): RecentVisits
}

/**
 * Places walked past lately, by their id and by their Wikidata item, so a place that comes
 * from another source next time is known all the same. A bundle counts with the ids of its
 * members: a stone seen on its own makes the bundle known, and the other way round.
 */
class RecentVisits(private val keys: Set<String>) {
    operator fun contains(poi: Poi): Boolean = keys(poi).any { it in keys }

    companion object {
        val None = RecentVisits(emptySet())

        internal fun keys(poi: Poi): List<String> =
            (listOf(poi.id) + poi.members.map { it.id } + listOfNotNull(poi.wikidata?.let { "$WIKIDATA$it" })).distinct()

        private const val WIKIDATA = "wikidata:"
    }
}

/** The [VisitLog] in its own small database, apart from the place cache. */
class Visits internal constructor(private val dao: VisitDao, private val clock: () -> Long) : VisitLog {
    constructor(database: VisitDatabase, clock: () -> Long = System::currentTimeMillis) : this(database.dao(), clock)

    override suspend fun record(places: List<Poi>) {
        val now = clock()
        dao.upsert(places.flatMap(RecentVisits::keys).distinct().map { VisitRow(it, now) })
    }

    /** Forgets what is older than [REMEMBERED] on the way. */
    override suspend fun recent(): RecentVisits {
        val since = clock() - REMEMBERED.inWholeMilliseconds
        dao.forget(before = since)
        return RecentVisits(dao.placesSince(since).toSet())
    }

    companion object {
        /** docs/SPEC.md, section 5, step 4. */
        val REMEMBERED = 30.days
    }
}

/**
 * Where [Visits] keeps the places walked past. Losing it costs only a month of novelty, so a
 * new schema starts empty.
 */
@Database(entities = [VisitRow::class], version = 1, exportSchema = false)
abstract class VisitDatabase : RoomDatabase() {
    internal abstract fun dao(): VisitDao

    companion object {
        fun open(context: Context): VisitDatabase =
            Room.databaseBuilder(context, VisitDatabase::class.java, "visits.db")
                .setDriver(AndroidSQLiteDriver())
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}

/** A place id or a Wikidata item (see [RecentVisits]), and when it was last walked past. */
@Entity(tableName = "visits")
internal data class VisitRow(@PrimaryKey val place: String, val visitedAt: Long)

@Dao
internal interface VisitDao {
    @Upsert
    suspend fun upsert(rows: List<VisitRow>)

    @Query("SELECT place FROM visits WHERE visitedAt >= :since")
    suspend fun placesSince(since: Long): List<String>

    @Query("DELETE FROM visits WHERE visitedAt < :before")
    suspend fun forget(before: Long)
}
