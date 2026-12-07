package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo

/**
 * Places that belong together shown as one place. Today that is the stumbling stones: several
 * lie at one house, and each drawn on its own would cover the map for one address (they are
 * never stops, see [STONE_ON_ROUTE_METERS]).
 *
 * Places without a [STONE_GROUP] group pass through unchanged and in order, followed by the
 * stones, bundled and sorted by id. The result does not depend on the order of [places].
 *
 * - Stones with the same address form one group; a stone more than [SAME_ADDRESS_METERS] from the
 *   group's first stone (the lowest id) starts another one, for a street name used elsewhere.
 * - Stones without an address are taken in id order. One joins the first group whose first
 *   stone is within [NEIGHBOR_METERS] and that has fewer than [MAX_NEIGHBORS] stones.
 * - A group of one stays the original place. A larger one becomes a place that has the
 *   lowest member's id (stable when stones are added, and its OpenStreetMap link works), the
 *   members' most common category (Historic on a tie) and their centroid. It has no name, text,
 *   Wikidata item, article or year of its own; the picture is the lowest member's that has one.
 *   [Poi.members] lists every stone by name, then id.
 */
fun bundle(places: List<Poi>): List<Poi> {
    val (stones, others) = places.partition { it.group.isStone() && it.members.isEmpty() }
    val groups = mutableListOf<List<Poi>>()
    val (addressed, unaddressed) = stones.sortedWith(BY_ID).partition { it.group != STONE_GROUP }
    for (sameAddress in addressed.groupBy { it.group }.values) {
        groups += gather(sameAddress) { stone, first, _ -> first.position.distanceTo(stone.position) <= SAME_ADDRESS_METERS }
    }
    groups += gather(unaddressed) { stone, first, size ->
        size < MAX_NEIGHBORS && first.position.distanceTo(stone.position) <= NEIGHBOR_METERS
    }
    return others + groups.map(::one).sortedWith(BY_ID)
}

/**
 * The group key of a stumbling stone without an address; one with an address adds `|street|number`,
 * or `|address` for a written address that does not end in a house number.
 */
const val STONE_GROUP = "stolperstein"

/** A stone this close to the first stone of an address is at that address, not at a street of the same name elsewhere. */
const val SAME_ADDRESS_METERS = 50.0

/** Stones without an address this close to a group's first stone belong to it. */
const val NEIGHBOR_METERS = 10.0

/** The size at which a group of stones without an address is full. */
const val MAX_NEIGHBORS = 8

internal fun String?.isStone() = this == STONE_GROUP || this?.startsWith("$STONE_GROUP|") == true

/**
 * Splits [stones], sorted by id, into groups: each stone joins the first group that [fits]
 * (given the group's first stone and its size), else starts one.
 */
private inline fun gather(stones: List<Poi>, fits: (stone: Poi, first: Poi, size: Int) -> Boolean): List<List<Poi>> {
    val groups = mutableListOf<MutableList<Poi>>()
    for (stone in stones) {
        val group = groups.firstOrNull { fits(stone, it.first(), it.size) }
        if (group != null) group += stone else groups += mutableListOf(stone)
    }
    return groups
}

private fun one(group: List<Poi>): Poi {
    if (group.size == 1) return group.single()
    val first = group.first()
    val counts = group.groupingBy { it.category }.eachCount()
    val most = counts.values.max()
    val tied = counts.filterValues { it == most }.keys
    return Poi(
        id = first.id,
        category = if (Category.Historic in tied) Category.Historic else tied.min(),
        position = LatLon(group.sumOf { it.position.lat } / group.size, group.sumOf { it.position.lon } / group.size),
        attribution = first.attribution,
        image = group.firstNotNullOfOrNull { it.image },
        group = first.group,
        members = group.map { Member(it.id, it.name, it.position) }.sortedWith(BY_NAME),
    )
}

/**
 * By the number in the id (`osm:node/<n>`), so `osm:node/9` comes before `osm:node/10`; an
 * id without a number comes after those with one, and ties go by the whole id.
 */
private val BY_ID = Comparator<Poi> { a, b -> compareIds(a.id, b.id) }

/** By name regardless of case, then as written, nameless last, then by id. */
private val BY_NAME = compareBy<Member, String?>(nullsLast()) { it.name?.lowercase() }
    .thenBy(nullsLast()) { it.name }
    .then { a, b -> compareIds(a.id, b.id) }

private fun compareIds(a: String, b: String): Int {
    val x = a.substringAfterLast('/').toLongOrNull()
    val y = b.substringAfterLast('/').toLongOrNull()
    return when {
        x != null && y != null && x != y -> x.compareTo(y)
        (x == null) != (y == null) -> if (x == null) 1 else -1
        else -> a.compareTo(b)
    }
}
