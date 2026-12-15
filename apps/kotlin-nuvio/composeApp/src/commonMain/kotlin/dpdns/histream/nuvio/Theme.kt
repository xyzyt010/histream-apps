package dpdns.histream.nuvio

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Nuvio default theme:
 * Background #0D0D0D · Elevated #1A1A1A · Card #222222 · Primary Accent #F5F5F5 · Muted #969CA3
 */
val NuvioColors = darkColorScheme(
    primary = Color(0xFFF5F5F5),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF303030),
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
val HeroBottomShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
val PillShape = RoundedCornerShape(percent = 50)
val CtaShape = RoundedCornerShape(40.dp)

@Composable
fun SimplexNuvioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NuvioColors, shapes = Shapes()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = NuvioColors.background,
            contentColor = NuvioColors.onBackground,
        ) {
            content()
        }
    }
}
