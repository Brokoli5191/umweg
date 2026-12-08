package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.boundsWidenedBy
import app.brokoli5191.umweg.core.wander.geo.distanceTo

/**
 * How far from the route a stumbling stone may lie and still be on it. Stones are set in the
 * pavement in front of a house, a few metres to about 15 m from the centre line of its street,
 * and the route runs along that line: a stone further away is at another street or in a
 * courtyard, and nobody walking the route passes it. A bundle (one address) is on the route
 * if its point is.
 */
const val STONE_ON_ROUTE_METERS = 15.0

/**
 * Whether this is a stumbling stone or a bundle of them (OpenStreetMap `memorial=stolperstein`).
 * Other memorials (plaques, monuments, a former synagogue's memorial) are not.
 */
val Poi.isStone: Boolean get() = group.isStone()

/**
 * [places] without the stumbling stones that do not lie on [route], within [STONE_ON_ROUTE_METERS]
 * of its line; everything else stays, in order.
 */
fun alongRoute(places: List<Poi>, route: List<LatLon>): List<Poi> {
    if (places.none { it.isStone }) return places
    val near = route.boundsWidenedBy(STONE_ON_ROUTE_METERS)
    return places.filter { !it.isStone || (near != null && it.position in near && route.distanceTo(it.position) <= STONE_ON_ROUTE_METERS) }
}
