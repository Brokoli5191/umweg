package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.Route

/**
 * The maneuver the banner and the ongoing notification show, for a walker on [route] at this progress.
 *
 * That is [RouteProgress.next], except at the start: the first maneuver (Depart: "Walk south on the
 * footway.") counts as passed with the first fix, but it is the one that says which way to go. It
 * stays up, with the distance to the next maneuver, while the walker has covered less than
 * [START_SHOWN_METERS] of the route and the next maneuver is more than [NEXT_NEAR_METERS] ahead.
 * Announcements are not affected: they follow [RouteProgress.next].
 */
fun RouteProgress.shownOn(route: Route): UpcomingManeuver? {
    val next = next ?: return null
    val depart = route.maneuvers.firstOrNull()?.takeIf { it.kind == ManeuverKind.Depart } ?: return next
    if (next.index == 0 || alongMeters >= START_SHOWN_METERS || next.distanceMeters <= NEXT_NEAR_METERS) return next
    return UpcomingManeuver(index = 0, maneuver = depart, distanceMeters = next.distanceMeters)
}

/** The start instruction is shown for this much of the route. */
const val START_SHOWN_METERS = 30.0

/** A next maneuver this near takes the place of the start instruction. */
const val NEXT_NEAR_METERS = 100.0
