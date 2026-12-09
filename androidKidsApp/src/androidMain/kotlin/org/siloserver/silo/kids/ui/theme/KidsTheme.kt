package org.siloserver.silo.kids.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private fun kidsColorScheme(palette: KidsPalette) = darkColorScheme(
    primary = KidsColors.Yellow,
    onPrimary = palette.ground,
    secondary = KidsColors.Blue,
    onSecondary = KidsColors.White,
    tertiary = KidsColors.Orange,
    error = KidsColors.Raspberry,
    onError = KidsColors.White,
    background = palette.ground,
    onBackground = KidsColors.White,
    surface = palette.panel,
    onSurface = KidsColors.White,
    surfaceVariant = palette.panelRaised,
    onSurfaceVariant = palette.soft,
    outline = palette.indigo,
)

private val KidsTypography = Typography(
    headlineLarge = KidsType.Title,
    headlineMedium = KidsType.Heading,
    titleLarge = KidsType.Heading,
    titleMedium = KidsType.Label,
    labelLarge = KidsType.Button,
    bodyLarge = KidsType.Body,
    bodyMedium = KidsType.Small,
)

@Composable
fun KidsTheme(content: @Composable () -> Unit) {
    val palette = KidsColors.palette
    val scheme = remember(palette) { kidsColorScheme(palette) }
    MaterialTheme(colorScheme = scheme, typography = KidsTypography, content = content)
}
