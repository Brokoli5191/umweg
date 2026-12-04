package app.brokoli5191.umweg.core.design.stop

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.glyph.Glyph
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

/** What a place is called: its name, or its category's for a place without one. */
@Composable
fun Poi.title(): String = name ?: stringResource(category.label)
