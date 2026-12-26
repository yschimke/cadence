package ee.schimke.cadence.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What only the desktop app knows: the font it ships and whether the system is dark. */
data class DesktopStyle(val fontFamily: FontFamily, val darkTheme: Boolean)

/**
 * [CadenceTheme] sized for a window and a pointer: smaller type without phone letter spacing,
 * tighter targets, and blue rather than amber behind selected and tonal parts.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CadenceDesktopTheme(style: DesktopStyle, content: @Composable () -> Unit) {
  MaterialExpressiveTheme(
    colorScheme = (if (style.darkTheme) CadenceDarkColors else CadenceLightColors).desktop(),
    typography = desktopTypography(style.fontFamily),
    motionScheme = MotionScheme.expressive(),
  ) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 32.dp) {
      // The window itself has no colour, and text outside a surface would be black in the dark.
      Surface(
        Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        content = content,
      )
    }
  }
}

private fun ColorScheme.desktop() =
  copy(secondaryContainer = primaryContainer, onSecondaryContainer = onPrimaryContainer)

private fun desktopTypography(family: FontFamily): Typography {
  fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
      fontFamily = family,
      fontWeight = weight,
      fontSize = size.sp,
      lineHeight = line.sp,
      letterSpacing = 0.sp,
    )
  return Typography(
    displayLarge = style(40, 48, FontWeight.SemiBold),
    displayMedium = style(34, 42, FontWeight.SemiBold),
    displaySmall = style(28, 36, FontWeight.SemiBold),
    headlineLarge = style(26, 34, FontWeight.SemiBold),
    headlineMedium = style(22, 30, FontWeight.SemiBold),
    headlineSmall = style(20, 28, FontWeight.SemiBold),
    titleLarge = style(18, 25, FontWeight.SemiBold),
    titleMedium = style(15, 21, FontWeight.SemiBold),
    titleSmall = style(13, 18, FontWeight.Medium),
    bodyLarge = style(14, 20),
    bodyMedium = style(13, 18),
    bodySmall = style(12, 17),
    labelLarge = style(13, 18, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 15, FontWeight.Medium),
  )
}
