package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LeafCoachLightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = OnForestPrimary,
    primaryContainer = ForestPrimaryContainer,
    onPrimaryContainer = OnForestPrimaryContainer,
    secondary = TerracottaSecondary,
    onSecondary = OnTerracottaSecondary,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = OchreTertiary,
    onTertiary = OnOchreTertiary,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = OnOchreContainer,
    background = AlabasterBackground,
    onBackground = OnAlabaster,
    surface = ParchmentSurface,
    onSurface = OnAlabaster,
    surfaceVariant = SageSurfaceVariant,
    onSurfaceVariant = OnSageSurfaceVariant,
    outline = BotanicalOutline,
    outlineVariant = BotanicalOutlineVariant,
    error = BerryError,
    onError = OnBerryError,
    errorContainer = BerryErrorContainer,
    onErrorContainer = OnBerryErrorContainer
)

private val LeafCoachDarkColorScheme = darkColorScheme(
    primary = ForestPrimaryDark,
    onPrimary = OnForestPrimaryDark,
    primaryContainer = ForestPrimaryContainerDark,
    onPrimaryContainer = OnForestPrimaryContainerDark,
    secondary = TerracottaSecondaryDark,
    onSecondary = OnTerracottaSecondaryDark,
    secondaryContainer = TerracottaContainerDark,
    onSecondaryContainer = OnTerracottaContainerDark,
    tertiary = OchreTertiaryDark,
    onTertiary = OnOchreTertiaryDark,
    tertiaryContainer = OchreContainerDark,
    onTertiaryContainer = OnOchreContainerDark,
    background = MossBackgroundDark,
    onBackground = OnMossDark,
    surface = MossSurfaceDark,
    onSurface = OnMossDark,
    surfaceVariant = MossSurfaceVariantDark,
    onSurfaceVariant = OnMossSurfaceVariantDark,
    outline = MossOutlineDark,
    outlineVariant = MossOutlineVariantDark,
    error = BerryErrorDark,
    onError = OnBerryErrorDark,
    errorContainer = BerryErrorContainerDark,
    onErrorContainer = OnBerryErrorContainerDark
)

val LeafCoachShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LeafCoachTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) LeafCoachDarkColorScheme else LeafCoachLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LeafCoachTypography,
        shapes = LeafCoachShapes,
        content = content
    )
}
