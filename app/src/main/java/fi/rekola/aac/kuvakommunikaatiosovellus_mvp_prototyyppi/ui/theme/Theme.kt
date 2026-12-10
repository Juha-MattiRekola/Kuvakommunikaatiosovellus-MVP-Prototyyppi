package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = CalmDarkPrimary,
    onPrimary = Color(0xFF00363C),
    secondary = Color(0xFFB4C9CC),
    background = CalmDarkBackground,
    onBackground = CalmDarkText,
    surface = CalmDarkSurface,
    onSurface = CalmDarkText,
    surfaceVariant = Color(0xFF36484B),
    onSurfaceVariant = Color(0xFFD0DEDF),
    surfaceContainer = Color(0xFF213234),
    surfaceContainerHigh = Color(0xFF2B3C3E),
    secondaryContainer = Color(0xFF344C50),
    onSecondaryContainer = Color(0xFFD2E7EA),
)

private val LightColorScheme = lightColorScheme(
    primary = CalmLightPrimary,
    onPrimary = Color.White,
    secondary = Color(0xFF405F64),
    background = CalmLightBackground,
    onBackground = CalmLightText,
    surface = CalmLightSurface,
    onSurface = CalmLightText,
    surfaceVariant = Color(0xFFDCE7E8),
    onSurfaceVariant = Color(0xFF36484B),
    surfaceContainer = Color(0xFFECF2F2),
    surfaceContainerHigh = Color(0xFFE0EBEC),
    secondaryContainer = Color(0xFFD4E8EB),
    onSecondaryContainer = Color(0xFF17383D),
)

@Composable
fun KuvakommunikaatiosovellusMVPPrototyyppiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}