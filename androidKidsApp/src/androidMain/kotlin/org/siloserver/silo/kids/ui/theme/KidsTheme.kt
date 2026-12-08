package org.siloserver.silo.kids.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val KidsColorScheme = darkColorScheme(
    primary = KidsColors.Yellow,
    onPrimary = KidsColors.OnYellow,
    secondary = KidsColors.Blue,
    onSecondary = KidsColors.White,
    tertiary = KidsColors.Orange,
    error = KidsColors.Raspberry,
    onError = KidsColors.White,
    background = KidsColors.Ground,
    onBackground = KidsColors.White,
    surface = KidsColors.Panel,
    onSurface = KidsColors.White,
    surfaceVariant = KidsColors.PanelRaised,
    onSurfaceVariant = KidsColors.Soft,
    outline = KidsColors.Indigo,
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
    MaterialTheme(colorScheme = KidsColorScheme, typography = KidsTypography, content = content)
}
