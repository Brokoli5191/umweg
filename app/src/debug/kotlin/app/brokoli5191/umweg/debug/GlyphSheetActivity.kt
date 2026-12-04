package app.brokoli5191.umweg.debug

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/** Debug builds only: the glyph sheet (docs/ASSETS.md). */
class GlyphSheetActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { UmwegTheme { GlyphSheet() } }
    }
}
