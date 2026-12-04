package app.brokoli5191.umweg.core.design.component

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * A picture from the web that fades in once it is there, unless the system's animations are
 * off (docs/SPEC.md, section 2, "Motion"). Coil fades on a clock of its own, which the
 * system's animation scale does not reach, so the fade is decided here, per picture.
 */
@Composable
fun WebPicture(url: String, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val fade = ValueAnimator.areAnimatorsEnabled()
    val request = remember(context, url, fade) { ImageRequest.Builder(context).data(url).crossfade(fade).build() }
    AsyncImage(model = request, contentDescription = contentDescription, modifier = modifier, contentScale = contentScale)
}
