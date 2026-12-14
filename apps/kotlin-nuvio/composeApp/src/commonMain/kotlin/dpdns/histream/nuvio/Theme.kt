package dpdns.histream.nuvio

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Nuvio default theme (verified from NuvioMedia/NuvioMobile sources):
 * AMOLED-adjacent dark, monochrome WHITE accent, JetBrains-like clean type.
 * bg #0D0D0D · surface #1A1A1A · surfaceVariant #222222 · text #F5F7F8 · muted #969CA3
 */
val NuvioColors = darkColorScheme(
    primary = Color(0xFFF5F5F5),
    onPrimary = Color(0xFF111111),
    secondary = Color(0xFFE0E0E0),
    onSecondary = Color(0xFF111111),
    background = Color(0xFF0D0D0D),
    onBackground = Color(0xFFF5F7F8),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xFFF5F7F8),
    surfaceVariant = Color(0xFF222222),
    onSurfaceVariant = Color(0xFF969CA3),
    outline = Color(0xFF252A2A),
    error = Color(0xFFE36A8A),
    onError = Color(0xFF111111),
)

val PosterShape = RoundedCornerShape(12.dp)
val CardShape = RoundedCornerShape(16.dp)
val PillShape = RoundedCornerShape(percent = 50)

@Composable
fun HistreamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NuvioColors, shapes = Shapes()) {
        Surface(modifier = Modifier.fillMaxSize(), color = NuvioColors.background, contentColor = NuvioColors.onBackground) {
            content()
        }
    }
}
