package com.example.limbuszhcn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF254B40), onPrimary = Color(0xFFFAF9F5),
    secondary = Color(0xFF315A4C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9EEE7), onSecondaryContainer = Color(0xFF466153),
    background = Color(0xFFF0F2EE), onBackground = Color(0xFF252C28),
    surface = Color(0xFFF0F2EE), onSurface = Color(0xFF252C28),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFF0F2EE), surfaceContainerLow = Color(0xFFF0F2EE),
    surfaceContainer = Color(0xFFEAEDE8), surfaceContainerHigh = Color(0xFFE5EAE3),
    surfaceVariant = Color(0xFFECEDE6), onSurfaceVariant = Color(0xFF616B63),
    outline = Color(0xFF8B958B), outlineVariant = Color(0xFFE0E4DA),
    error = Color(0xFFB33F37), errorContainer = Color(0xFFFBECE9),
    scrim = Color(0xFF171A22)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC3D5C4), onPrimary = Color(0xFF203B30),
    secondary = Color(0xFFB7CDBD), onSecondary = Color(0xFF213B30),
    secondaryContainer = Color(0xFF25352D), onSecondaryContainer = Color(0xFFB8CDBD),
    background = Color(0xFF202722), onBackground = Color(0xFFE5E9DF),
    surface = Color(0xFF202722), onSurface = Color(0xFFE5E9DF),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF202722), surfaceContainerLow = Color(0xFF202722),
    surfaceContainer = Color(0xFF253029), surfaceContainerHigh = Color(0xFF2B352E),
    surfaceVariant = Color(0xFF2B352E), onSurfaceVariant = Color(0xFFAAB5A9),
    outline = Color(0xFF788377), outlineVariant = Color(0xFF354136),
    error = Color(0xFFFFB4AA), errorContainer = Color(0xFF422822),
    scrim = Color.Black
)

@Composable
fun LimbusZhCNTheme(darkTheme: Boolean = isSystemInDarkTheme(), firstVisits:Boolean=false, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) DisposableEffect(view, darkTheme) {
        val activity = generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
        activity?.window?.let { window ->
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(colors.background.toArgb()))
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
        }
        onDispose { }
    }
    MaterialTheme(colorScheme = colors, typography = Typography, shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(32.dp))) {
        com.example.limbuszhcn.FirstVisitHost(firstVisits){ com.example.limbuszhcn.SafeTextInput(content) }
    }
}
