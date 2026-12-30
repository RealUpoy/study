package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor

private val EditorialCharcoalScheme = darkColorScheme(
    primary = AccentIndigo,
    onPrimary = ObsidianDeep,
    primaryContainer = AccentIndigoSoft,
    onPrimaryContainer = TextChalk,
    secondary = AccentMint,
    onSecondary = ObsidianDeep,
    secondaryContainer = AccentMintSoft,
    onSecondaryContainer = AccentMint,
    tertiary = WarningAmber,
    onTertiary = ObsidianDeep,
    tertiaryContainer = WarningAmberSoft,
    onTertiaryContainer = WarningAmber,
    error = DangerCoral,
    onError = ObsidianDeep,
    errorContainer = DangerCoralSoft,
    onErrorContainer = DangerCoral,
    background = ObsidianBg,
    onBackground = TextChalk,
    surface = SurfaceSlate,
    onSurface = TextChalk,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSteel,
    surfaceContainerLowest = ObsidianDeep,
    surfaceContainerLow = SurfaceSlate,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHighest,
    surfaceContainerHighest = SurfaceHighest,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
)

private val EditorialShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

@Composable
fun FocusStudyTheme(
    language: AppLanguage = AppLanguage.EN,
    content: @Composable () -> Unit,
) {
    val isPersian = language == AppLanguage.FA
    val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    val typography = buildAppTypography(isPersian)
    val strings = stringsFor(language)

    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection,
    ) {
        MaterialTheme(
            colorScheme = EditorialCharcoalScheme,
            typography = typography,
            shapes = EditorialShapes,
            content = content,
        )
    }
}
