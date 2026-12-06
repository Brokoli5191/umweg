package app.brokoli5191.umweg.debug

import android.os.Bundle
import androidx.activity.compose.setContent
import app.brokoli5191.umweg.UmwegActivity
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.palette

/** Debug builds only: the glyph sheet (docs/ASSETS.md). */
class GlyphSheetActivity : UmwegActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UmwegTheme(appearance.palette) { GlyphSheet() } }
    }
}
