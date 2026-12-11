package app.brokoli5191.umweg.core.data.walk

import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.plan.WanderPlan
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi

/**
 * A planned walk, handed from planning to navigation with what planning again on the way needs
 * (docs/SPEC.md, flow C).
 *
 * @property end the destination.
 * @property detour the extra time chosen, as a share of the direct walk (0.3 for +30 %).
 * @property score how much a place is worth a detour, as the plan scored it.
 * @property circuity how much longer the streets are than straight lines, as planned.
 * @property others the places the walk could have visited and does not, shown on request.
 * @property languages the order place texts are picked in, for the detail sheet.
 * @property closed the grounds of the parks that may be closed while the walk was planned to
 *   run; a walk planned again on the way keeps out of them as the plan did.
 */
class Walk(
    val plan: WanderPlan,
    val end: LatLon,
    val detour: Double,
    val score: (Poi) -> Double,
    val circuity: Double = Corridor.CIRCUITY,
    val others: List<Poi> = emptyList(),
    val languages: List<String> = emptyList(),
    val closed: List<ParkArea> = emptyList(),
)
