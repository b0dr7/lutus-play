package app.lutusplay.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Accent = Color(0xFFFF3D3D)
val SurfaceDark = Color(0xFF141416)
val SurfaceDarkElevated = Color(0xFF1E1E22)
val BackgroundDark = Color(0xFF0B0B0C)
val BackgroundLight = Color(0xFFFBFBFD)
val SurfaceLight = Color(0xFFF1F1F5)

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Color(0xFFEDEDF2),
    onSecondary = Color(0xFF121214),
    background = BackgroundDark,
    onBackground = Color(0xFFF3F3F5),
    surface = SurfaceDark,
    onSurface = Color(0xFFF3F3F5),
    surfaceVariant = SurfaceDarkElevated,
    onSurfaceVariant = Color(0xFFB7B7C0),
    outline = Color(0xFF2D2D33),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFD82424),
    onPrimary = Color.White,
    secondary = Color(0xFF1B1B1F),
    onSecondary = Color.White,
    background = BackgroundLight,
    onBackground = Color(0xFF121214),
    surface = SurfaceLight,
    onSurface = Color(0xFF121214),
    surfaceVariant = Color(0xFFE7E7EC),
    onSurfaceVariant = Color(0xFF5C5C66),
    outline = Color(0xFFD5D5DE),
)

private val LutusPlayTypography = Typography().let { base ->
    Typography(
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        bodyMedium = base.bodyMedium.copy(fontSize = 14.sp),
        labelSmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
        ),
    )
}

@Composable
fun LutusPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = LutusPlayTypography,
        content = content,
    )
}

/** Finds the hosting Activity through arbitrary Context wrappers. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
