package dpdns.histream.nuvio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

@Composable
actual fun PlatformRatingIcon(icon: String, size: Dp) {
    val ctx = LocalContext.current
    val resId = remember(icon) {
        ctx.resources.getIdentifier("rating_${icon.replace('-', '_')}", "drawable", ctx.packageName)
    }
    if (resId != 0) {
        val mod = if (icon == "tmdb") Modifier.height(size).aspectRatio(1.376f) else Modifier.size(size)
        Image(painter = painterResource(resId), contentDescription = icon, modifier = mod, contentScale = ContentScale.Fit)
    }
}
