package app.brokoli5191.umweg.feature.plan

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.map.UmwegMap
import app.brokoli5191.umweg.core.design.text.Wordmark
import app.brokoli5191.umweg.core.design.theme.UmwegTheme

/** Flow A, "Plan": the full-screen map with the wordmark. Search and the detour control follow. */
@Composable
fun PlanScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(UmwegTheme.colors.paper)) {
        UmwegMap(Modifier.fillMaxSize())
        Wordmark(
            Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
}

@Preview(name = "paper", showBackground = true)
@Composable
private fun PlanScreenPaperPreview() {
    UmwegTheme(darkTheme = false) { PlanScreen() }
}

@Preview(name = "night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlanScreenNightPreview() {
    UmwegTheme(darkTheme = true) { PlanScreen() }
}

@Preview(name = "rtl", showBackground = true, locale = "ar")
@Composable
private fun PlanScreenRtlPreview() {
    UmwegTheme(darkTheme = false) { PlanScreen() }
}
