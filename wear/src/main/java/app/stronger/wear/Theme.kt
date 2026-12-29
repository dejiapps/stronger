package app.stronger.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/**
 * Stronger's violet, from its icon, on the black a watch screen wants. Fixed rather than taken from the
 * watch face, so the app looks like itself on every watch.
 */
internal val StrongerColors = ColorScheme(
    primary = Color(0xFFD3BCFD),
    primaryDim = Color(0xFFB69DF0),
    primaryContainer = Color(0xFF4A3880),
    onPrimary = Color(0xFF38265C),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFCDC2DB),
    secondaryDim = Color(0xFFB0A7C0),
    secondaryContainer = Color(0xFF4A4458),
    onSecondary = Color(0xFF342D40),
    onSecondaryContainer = Color(0xFFE9DEF8),
    tertiary = Color(0xFFF0B8C5),
    tertiaryDim = Color(0xFFD29DAC),
    tertiaryContainer = Color(0xFF643B46),
    onTertiary = Color(0xFF4A2531),
    onTertiaryContainer = Color(0xFFFFD9E1),
    surfaceContainerLow = Color(0xFF1C1924),
    surfaceContainer = Color(0xFF26222F),
    surfaceContainerHigh = Color(0xFF332E3E),
    onSurface = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFFCAC4D0),
    outline = Color(0xFF948F99),
    outlineVariant = Color(0xFF49454F),
    background = Color.Black,
    onBackground = Color(0xFFE7E0EC),
)

@Composable
fun StrongerWatchTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = StrongerColors, content = content)
