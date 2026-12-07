package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.distanceTo
import java.text.Normalizer

/**
 * Near-duplicates across sources (docs/SPEC.md, section 5): two places are the same if they
 * share a Wikidata item and lie within [itemRadiusMeters], or have similar names and lie within
 * [nameRadiusMeters]. Two stumbling stones never merge by name: each stands for one person, and
 * stones of people with the same or a similar name at one address stay apart. A stone is
 * never merged with a place that is not one (a plaque for the same person). The one with the higher [score], taken without its article, stays; it
 * takes over what it lacks from the others (name, item, picture, text), each with its own
 * credit, and of two articles the one with which it scores higher. A record that is
 * [Poi.enrichOnly] never stays as the base and is dropped unless it merges into a place.
 */
fun dedupe(
    places: List<Poi>,
    score: (Poi) -> Double,
    nameRadiusMeters: Double = NAME_RADIUS_METERS,
    itemRadiusMeters: Double = ITEM_RADIUS_METERS,
): List<Poi> {
    // An article moves to the kept place anyway, so it does not decide which place is kept.
    val ranked = places.sortedWith(compareBy<Poi> { it.enrichOnly }.thenByDescending { score(it.copy(article = null)) }.thenBy { it.id })
    val kept = mutableListOf<Poi>()
    for (place in ranked) {
        val key = nameKey(place.name)
        val index = kept.indexOfFirst { other ->
            // A stone in the pavement and a plaque on the wall are different objects.
            if (place.isStone != other.isStone) return@indexOfFirst false
            val distance = other.position.distanceTo(place.position)
            (place.wikidata != null && place.wikidata == other.wikidata && distance <= itemRadiusMeters) ||
                (key != null && distance <= nameRadiusMeters && !(place.group != null && other.group != null) && similar(key, nameKey(other.name)))
        }
        if (index < 0) kept += place else kept[index] = kept[index].absorb(place, score)
    }
    return kept.filterNot { it.enrichOnly }
}

/** Spec: duplicates lie within 25 m of each other. */
const val NAME_RADIUS_METERS = 25.0

/**
 * A shared Wikidata item is proof enough at a larger distance: an article's coordinate and a
 * building's center can be far apart.
 */
const val ITEM_RADIUS_METERS = 250.0

private fun Poi.absorb(other: Poi, score: (Poi) -> Double): Poi = copy(
    name = name?.takeIf { it.isNotBlank() } ?: other.name,
    wikidata = wikidata ?: other.wikidata,
    article = betterArticle(other, score),
    image = image ?: other.image,
    text = betterText(other),
    year = year ?: other.year,
)

/**
 * This place's text, or the other's if this place has none or only an inscription and the other
 * has a description (the other's credit is its source).
 */
private fun Poi.betterText(other: Poi): Text? {
    val theirs = other.text?.let { it.copy(credit = it.credit ?: other.attribution) } ?: return text
    return if (text == null || (text.inscription && !theirs.inscription)) theirs else text
}

/**
 * Of the two articles, the one with which the place scores higher; on a tie, this place's own.
 * Its own stays when the two places have different Wikidata items, since the other article
 * then describes something else.
 */
private fun Poi.betterArticle(other: Poi, score: (Poi) -> Double): Article? {
    val theirs = other.article ?: return article
    val own = article ?: return theirs
    if (wikidata != null && other.wikidata != null && wikidata != other.wikidata) return own
    return if (score(copy(article = theirs)) > score(copy(article = own))) theirs else own
}

/** Lowercase letters and digits only, accents removed; null for a missing or too short name. */
internal fun nameKey(name: String?): String? {
    if (name == null) return null
    val folded = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace("ß", "ss")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
    return folded.takeIf { it.length >= 3 }
}

/** Equal, or one name is the other with words added ("Leopoldsbrunnen" in "Der Leopoldsbrunnen"). */
private fun similar(a: String, b: String?): Boolean {
    if (b == null) return false
    if (a == b) return true
    val (short, long) = if (a.length <= b.length) a to b else b to a
    return short.length >= 4 && " $long ".contains(" $short ")
}
