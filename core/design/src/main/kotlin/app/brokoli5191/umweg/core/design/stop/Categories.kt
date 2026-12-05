package app.brokoli5191.umweg.core.design.stop

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi

/** The glyph a stop of this category is drawn with, on the map and in the sheet. */
val Category.glyph: Glyph
    get() = when (this) {
        Category.Art -> Glyph.CatArt
        Category.Tree -> Glyph.CatTree
        Category.Historic -> Glyph.CatHistoric
        Category.Curiosity -> Glyph.CatCuriosity
        Category.Fountain -> Glyph.CatFountain
        Category.Park -> Glyph.CatPark
        Category.Notable -> Glyph.CatNotable
    }

/** The category's name, shown next to its glyph and as the title of a place without a name. */
@get:StringRes
val Category.label: Int
    get() = when (this) {
        Category.Art -> R.string.category_art
        Category.Tree -> R.string.category_tree
        Category.Historic -> R.string.category_historic
        Category.Curiosity -> R.string.category_curiosity
        Category.Fountain -> R.string.category_fountain
        Category.Park -> R.string.category_park
        Category.Notable -> R.string.category_notable
    }

/**
 * The category's name for running text: [label] with its first letter capitalised in the UI
 * language ([rememberUiLocale]); the labels themselves are written to be used as titles, which
 * are lowercase.
 */
@Composable
fun Category.displayLabel(): String {
    val locale = rememberUiLocale()
    return stringResource(label).replaceFirstChar { it.titlecase(locale) }
}

/**
 * What a place is called: its name, or for a bundle how many places it holds ("5 stumbling
 * stones"), or its category's for a place without a name.
 */
@Composable
fun Poi.title(): String = when {
    isBundle -> pluralStringResource(R.plurals.stop_stones, members.size, members.size)
    else -> name ?: stringResource(category.label)
}

/** [title] for code outside a composition, such as a notification; [resources] speak the app's language. */
fun Poi.title(resources: Resources): String = when {
    isBundle -> resources.getQuantityString(R.plurals.stop_stones, members.size, members.size)
    else -> name ?: resources.getString(category.label)
}

/** Whether [title] is something other than the category's name, so the category is worth showing under it. */
val Poi.hasOwnTitle: Boolean get() = isBundle || name != null
