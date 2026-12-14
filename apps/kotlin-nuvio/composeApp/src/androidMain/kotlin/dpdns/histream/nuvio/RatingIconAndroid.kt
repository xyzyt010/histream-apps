package dpdns.histream.nuvio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

/** Agency icons ship as rating_{agency}.png drawables (mdblist/imdb/tmdb/rt…). */
@Composable
actual fun PlatformRatingIcon(icon: String, size: Dp) {
    val ctx = LocalContext.current
    val resId = remember(icon) {
        ctx.resources.getIdentifier("rating_${icon.replace('-', '_')}", "drawable", ctx.packageName)
    }
    if (resId != 0) {
        Image(painter = painterResource(resId), contentDescription = icon, modifier = Modifier.size(size))
    }
}
