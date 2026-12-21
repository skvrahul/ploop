package app.ploop.ui

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

internal data class PloopColors(
    val canvas: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val sleep: Color,
    val load: Color,
    val positive: Color,
    val caution: Color,
    val concern: Color,
    val divider: Color,
    val awake: Color,
    val lightSleep: Color,
    val deepSleep: Color,
)

private val DarkColors = PloopColors(
    canvas = Color(0xFF101618),
    surface = Color(0xFF1B2427),
    text = Color(0xFFF1F5F4),
    muted = Color(0xFFB4C1C5),
    border = Color(0xFF65777C),
    sleep = Color(0xFF98B8FF),
    load = Color(0xFF69D6E8),
    positive = Color(0xFF7DE2B5),
    caution = Color(0xFFF4C76C),
    concern = Color(0xFFFF9F96),
    divider = Color(0xFF314044),
    awake = Color(0xFFC5D0D4),
    lightSleep = Color(0xFF7E93B8),
    deepSleep = Color(0xFF3E5C8F),
)

private val LightColors = PloopColors(
    canvas = Color(0xFFF4F7F6),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF172124),
    muted = Color(0xFF52636A),
    border = Color(0xFF78898D),
    sleep = Color(0xFF315FA8),
    load = Color(0xFF006B7B),
    positive = Color(0xFF146B46),
    caution = Color(0xFF865900),
    concern = Color(0xFFA33232),
    divider = Color(0xFFD5DEE0),
    awake = Color(0xFF5C6B70),
    lightSleep = Color(0xFF6E86B0),
    deepSleep = Color(0xFF1E3358),
)

private val LocalPloopColors = staticCompositionLocalOf { DarkColors }

internal object PloopPalette {
    val colors: PloopColors
        @Composable get() = LocalPloopColors.current
}

private val Sans = FontFamily.SansSerif

private fun type(size: TextUnit, weight: FontWeight, line: TextUnit) = TextStyle(
    fontFamily = Sans,
    fontWeight = weight,
    fontSize = size,
    lineHeight = line,
    fontFeatureSettings = "tnum",
)

private val Type = Typography(
    displayLarge = type(36.sp, FontWeight.SemiBold, 40.sp),
    headlineLarge = type(36.sp, FontWeight.SemiBold, 40.sp),
    headlineMedium = type(24.sp, FontWeight.SemiBold, 30.sp),
    titleLarge = type(20.sp, FontWeight.SemiBold, 26.sp),
    titleMedium = type(16.sp, FontWeight.Medium, 22.sp),
    bodyLarge = type(16.sp, FontWeight.Normal, 23.sp),
    bodyMedium = type(14.sp, FontWeight.Normal, 20.sp),
    labelLarge = type(13.sp, FontWeight.Medium, 18.sp),
    labelMedium = type(12.sp, FontWeight.Medium, 16.sp),
)

private val Corners = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun PloopTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.text,
            onPrimary = colors.canvas,
            primaryContainer = colors.surface,
            onPrimaryContainer = colors.text,
            secondary = colors.sleep,
            onSecondary = colors.canvas,
            tertiary = colors.load,
            onTertiary = colors.canvas,
            background = colors.canvas,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.surface,
            onSurfaceVariant = colors.muted,
            outline = colors.border,
            outlineVariant = colors.divider,
            error = colors.concern,
            onError = colors.canvas,
            surfaceTint = Color.Transparent,
        )
    } else {
        lightColorScheme(
            primary = colors.text,
            onPrimary = colors.canvas,
            primaryContainer = colors.surface,
            onPrimaryContainer = colors.text,
            secondary = colors.sleep,
            onSecondary = Color.White,
            tertiary = colors.load,
            onTertiary = Color.White,
            background = colors.canvas,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.surface,
            onSurfaceVariant = colors.muted,
            outline = colors.border,
            outlineVariant = colors.divider,
            error = colors.concern,
            onError = Color.White,
            surfaceTint = Color.Transparent,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = colors.canvas.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colors.canvas.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalPloopColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = Type, shapes = Corners, content = content)
    }
}

@Composable
internal fun recoveryStatusColor(label: String): Color = when (label) {
    "Strong" -> PloopPalette.colors.positive
    "Reduced", "Building" -> PloopPalette.colors.caution
    "Low" -> PloopPalette.colors.concern
    else -> PloopPalette.colors.muted
}

@Composable
internal fun loadStatusColor(label: String): Color = when (label) {
    "Light" -> PloopPalette.colors.positive
    "High" -> PloopPalette.colors.caution
    "Very high" -> PloopPalette.colors.concern
    else -> PloopPalette.colors.muted
}

@Composable
internal fun effectColor(effect: String): Color = when (effect) {
    "Helping" -> PloopPalette.colors.positive
    "Lower" -> PloopPalette.colors.concern
    else -> PloopPalette.colors.muted
}
