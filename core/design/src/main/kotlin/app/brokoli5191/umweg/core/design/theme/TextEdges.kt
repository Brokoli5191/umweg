package app.brokoli5191.umweg.core.design.theme

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection

/*
 * Every paragraph takes its direction from its own text (TextDirection.Content, set by the type
 * roles, the system-sans texts and the wordmark): from its first strong letter, else from the
 * layout. An English sentence stays left to right in a right-to-left layout, a Hebrew
 * inscription right to left in a left-to-right one. Laid out in the layout's direction instead,
 * a paragraph in the other script is cut into runs: "390 ft" reads "ft 390", a final "." moves
 * to the other end, and a line that fits left to right can wrap.
 *
 * Under TextDirection.Content, TextAlign.Start and End are the paragraph's own start and end, not
 * the layout's. So the type roles align to the layout's start edge ([startAlign]): the app's own
 * texts, names and titles stand where the rest of the screen starts. A data paragraph that is
 * read line by line (a place's description, a license text) asks for TextAlign.Start, its own
 * start: there its lines begin, also when it is not in the layout's direction. It also fills
 * the width it is given: an alignment places the lines only inside the text's box, and the box
 * of a paragraph of one line is as wide as its text, at the layout's start.
 */

/** The layout's start edge as a text alignment: left, and right in a right-to-left layout. */
internal fun LayoutDirection.startAlign(): TextAlign = if (this == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left

/** The layout's end edge as a text alignment: right, and left in a right-to-left layout. */
internal fun LayoutDirection.endAlign(): TextAlign = if (this == LayoutDirection.Rtl) TextAlign.Left else TextAlign.Right
