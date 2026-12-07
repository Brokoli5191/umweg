package app.brokoli5191.umweg.core.design.component

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * A picture from the web that fades in once it is there, unless the system's animations are
 * off (docs/SPEC.md, section 2, "Motion"). Coil fades on a clock of its own, which the
 * system's animation scale does not reach, so the fade is decided here, per picture. While it
 * loads, a skeleton fills its box, at once with [skeletonAtOnce] (the picture takes the place of
 * a skeleton already shown); a picture that fails to load says so through [onFailed], and the caller takes the box away: the
 * place then looks like one that has no picture.
 */
@Composable
fun WebPicture(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    skeletonAtOnce: Boolean = false,
    onFailed: () -> Unit = {},
) {
    val context = LocalContext.current
    val fade = ValueAnimator.areAnimatorsEnabled()
    val request = remember(context, url, fade) { ImageRequest.Builder(context).data(url).crossfade(fade).build() }
    var loading by remember(url) { mutableStateOf(true) }
    Box(modifier, propagateMinConstraints = true) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            onState = {
                loading = it is AsyncImagePainter.State.Loading || it is AsyncImagePainter.State.Empty
                if (it is AsyncImagePainter.State.Error) onFailed()
            },
            contentScale = contentScale,
        )
        if (rememberSkeletonShown(loading, immediate = skeletonAtOnce)) SkeletonBlock(Modifier.matchParentSize())
    }
}
