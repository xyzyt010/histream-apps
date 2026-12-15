package dpdns.histream.nuvio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp

@Composable
actual fun PlatformRatingIcon(icon: String, size: Dp) {
    val bmp = remember(icon) {
        val bytes = object {}.javaClass.getResourceAsStream("/ratings/$icon.png")?.readBytes()
        bytes?.let { decodeImage(it) }
    }
    if (bmp != null) {
        val mod = if (icon == "tmdb") Modifier.height(size).aspectRatio(1.376f) else Modifier.size(size)
        Image(bitmap = bmp, contentDescription = icon, modifier = mod, contentScale = ContentScale.Fit)
    }
}
