package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/** Finds places worth passing, and street trees, in an area. */
interface PoiSource {
    /** Stable id; the prefix of every place id it returns and part of the cache key. */
    val id: String

    /** How long what this source returns may be kept. */
    val ttl: Duration get() = POI_TTL

    /**
     * True if [fetch] returns everything the source has, whatever the box: a static file that is
     * downloaded once and kept for [ttl].
     */
    val whole: Boolean get() = false

    /**
     * What the source has inside [box]. [languages] is the order in which names and texts are
     * preferred: the app language first, then the city's languages, then English.
     *
     * @throws java.io.IOException if the source cannot be reached or answers with an error.
     */
    suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch

    /**
     * [fetch] with how many features the box holds in all, if the source says so. When an answer
     * is [PoiBatch.truncated], the cache uses that to cut the box into enough parts at once.
     */
    suspend fun fetchCounted(box: BoundingBox, languages: List<String>): Counted = Counted(fetch(box, languages))

    /**
     * Whom to credit for the street trees [fetch] returns, named in the first of [languages]
     * the source has: a tree-lined stretch made of them is shown with it. Null if the source
     * has no trees.
     */
    fun treeCredit(languages: List<String>): Attribution? = null

    companion object {
        /** docs/SPEC.md, section 4: places are cached for seven days. */
        val POI_TTL: Duration = 7.days
    }
}

/** What a source found, and how many features the area holds in all ([matched]) where the source knows. */
data class Counted(val batch: PoiBatch, val matched: Int? = null)

/**
 * A place as the detail sheet shows it. [final] is false when a lookup it depends on failed and
 * the place is shown with what there was instead: it is not worth keeping, the next look asks again.
 */
data class Details(val poi: Poi, val final: Boolean = true)

/** The first of [languages] that [values] has a non-blank entry for, with that language. */
internal fun pick(values: Map<String, String>, languages: List<String>): Pair<String, String>? =
    languages.firstNotNullOfOrNull { lang -> values[lang]?.takeIf { it.isNotBlank() }?.let { lang to it } }
        ?: values.entries.firstOrNull { it.value.isNotBlank() }?.let { it.key to it.value }

/** The first year (1000–2199) written in [text], e.g. 1913 in "1913 / 1958 (Kopie)". */
internal fun yearIn(text: String?): Int? =
    text?.let { YEAR.find(it)?.value?.toInt() }

private val YEAR = Regex("(?<![0-9])(1[0-9]{3}|2[01][0-9]{2})(?![0-9])")
