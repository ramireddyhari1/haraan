package com.haraan.app.theme

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(primary = Purple80, secondary = PurpleGrey80, tertiary = Pink80)

private val LightColorScheme =
  lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40,

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
  )

@Composable
fun ThannaTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Dynamic color is available on Android 12+
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  // Narrow phones. The layouts are drawn for ~400–450dp-wide screens; a 360dp phone
  // (most budget Androids) squeezed them — cut tab labels, a search box shrunk to "Se…",
  // names ellipsised beside buttons. Below 400dp the whole UI is drawn as if the screen
  // were 400dp wide, shrinking at most 10% (360dp is the floor), so every screen keeps the
  // proportions it was designed in. Wider phones are untouched.
  // The system font size is honoured up to 1.2×; past that it broke rows that cannot
  // reflow (scores, tab strips), which is the same cap most large apps use.
  val base = LocalDensity.current
  val widthDp = LocalConfiguration.current.screenWidthDp
  val fit = if (widthDp in 1 until DESIGN_MIN_WIDTH_DP) {
    (widthDp / DESIGN_MIN_WIDTH_DP.toFloat()).coerceAtLeast(MAX_SHRINK)
  } else 1f
  val fontScale = base.fontScale.coerceAtMost(MAX_FONT_SCALE)
  val density = if (fit == 1f && fontScale == base.fontScale) base else Density(base.density * fit, fontScale)

  CompositionLocalProvider(LocalDensity provides density) {
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
  }
}

/** The narrowest width the screens are laid out for; narrower phones scale down to it. */
private const val DESIGN_MIN_WIDTH_DP = 400

/** Never shrink the UI by more than this, so text and touch targets stay comfortable. */
private const val MAX_SHRINK = 0.9f

/** The largest system font size the app follows. */
private const val MAX_FONT_SCALE = 1.2f
