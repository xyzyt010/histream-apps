package dpdns.histream.nuvio

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** Agency icons ship in jvmMain/resources/ratings/{agency}.png. */
@Composable
actual fun PlatformRatingIcon(icon: String, size: Dp) {
    val bmp = remember(icon) {
        val bytes = object {}.javaClass.getResourceAsStream("/ratings/$icon.png")?.readBytes()
        bytes?.let { decodeImage(it) }
    }
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = icon, modifier = Modifier.size(size))
    }
}
