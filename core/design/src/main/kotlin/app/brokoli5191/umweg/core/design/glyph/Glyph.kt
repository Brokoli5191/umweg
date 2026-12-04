package app.brokoli5191.umweg.core.design.glyph

import androidx.annotation.DrawableRes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.R

/**
 * The owner-drawn glyphs (docs/ASSETS.md), imported from `design/glyphs/` by the
 * `importGlyphs` task. They are black in the drawable and tinted at runtime.
 *
 * @property size the size the glyph is drawn for (its SVG canvas), usually its group's.
 */
enum class Glyph(@DrawableRes val drawable: Int, val group: GlyphGroup, val size: Dp = group.size) {
    CatArt(R.drawable.glyph_cat_art, GlyphGroup.Category),
    CatTree(R.drawable.glyph_cat_tree, GlyphGroup.Category),
    CatHistoric(R.drawable.glyph_cat_historic, GlyphGroup.Category),
    CatCuriosity(R.drawable.glyph_cat_curiosity, GlyphGroup.Category),
    CatFountain(R.drawable.glyph_cat_fountain, GlyphGroup.Category),
    CatPark(R.drawable.glyph_cat_park, GlyphGroup.Category),
    CatNotable(R.drawable.glyph_cat_notable, GlyphGroup.Category),

    MarkerStart(R.drawable.glyph_marker_start, GlyphGroup.Marker),
    MarkerDestination(R.drawable.glyph_marker_destination, GlyphGroup.Marker),
    MarkerPosition(R.drawable.glyph_marker_position, GlyphGroup.Marker),
    MarkerRailStop(R.drawable.glyph_marker_rail_stop, GlyphGroup.Marker, size = 16.dp),

    TurnStraight(R.drawable.glyph_turn_straight, GlyphGroup.Maneuver),
    TurnSlightLeft(R.drawable.glyph_turn_slight_left, GlyphGroup.Maneuver),
    TurnLeft(R.drawable.glyph_turn_left, GlyphGroup.Maneuver),
    TurnSharpLeft(R.drawable.glyph_turn_sharp_left, GlyphGroup.Maneuver),
    TurnSlightRight(R.drawable.glyph_turn_slight_right, GlyphGroup.Maneuver),
    TurnRight(R.drawable.glyph_turn_right, GlyphGroup.Maneuver),
    TurnSharpRight(R.drawable.glyph_turn_sharp_right, GlyphGroup.Maneuver),
    TurnUturn(R.drawable.glyph_turn_uturn, GlyphGroup.Maneuver),
    TurnArrive(R.drawable.glyph_turn_arrive, GlyphGroup.Maneuver),
    TurnStairs(R.drawable.glyph_turn_stairs, GlyphGroup.Maneuver),
    TurnGeneric(R.drawable.glyph_turn_generic, GlyphGroup.Maneuver),

    UiPlus(R.drawable.glyph_ui_plus, GlyphGroup.Ui),
    UiClose(R.drawable.glyph_ui_close, GlyphGroup.Ui),
    UiSearch(R.drawable.glyph_ui_search, GlyphGroup.Ui),
    UiRecenter(R.drawable.glyph_ui_recenter, GlyphGroup.Ui),
    UiEye(R.drawable.glyph_ui_eye, GlyphGroup.Ui),
    UiEyeOff(R.drawable.glyph_ui_eye_off, GlyphGroup.Ui),
    UiSettings(R.drawable.glyph_ui_settings, GlyphGroup.Ui),
    UiBack(R.drawable.glyph_ui_back, GlyphGroup.Ui),
    UiExternalLink(R.drawable.glyph_ui_external_link, GlyphGroup.Ui),
    UiInfo(R.drawable.glyph_ui_info, GlyphGroup.Ui),
    UiEnd(R.drawable.glyph_ui_end, GlyphGroup.Ui),

    Notification(R.drawable.glyph_notification, GlyphGroup.System),
}

enum class GlyphGroup(val size: Dp) {
    /** Category glyphs, drawn on a 32 x 32 grid. */
    Category(32.dp),

    /** Map markers, 32 x 32 (the rail stop dot is 16 x 16, see [Glyph.size]). */
    Marker(32.dp),

    /** Maneuver arrows, 24 x 24, never mirrored. */
    Maneuver(24.dp),

    /** Interface glyphs, 24 x 24. */
    Ui(24.dp),

    /** The notification small icon, 24 x 24. */
    System(24.dp),
}

object GlyphDefaults {
    /** Size of a stop or marker glyph on the map. */
    val MapMarkerSize: Dp = 28.dp
}
