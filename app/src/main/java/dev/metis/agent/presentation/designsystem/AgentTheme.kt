package dev.metis.agent.presentation.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

// Literal RGB values define the METIS palette; they are configuration, not algorithmic constants.
@Suppress("MagicNumber")
val AgentLightColors = lightColorScheme(
    primary = Color(0xFF285BDA), onPrimary = Color.White,
    primaryContainer = Color(0xFFE5EDFF), onPrimaryContainer = Color(0xFF112A62),
    secondary = Color(0xFF53627C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAF0F8), onSecondaryContainer = Color(0xFF18243B),
    tertiary = Color(0xFF285BDA), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5EDFF), onTertiaryContainer = Color(0xFF112A62),
    background = Color(0xFFF7F9FE), onBackground = Color(0xFF18243B),
    surface = Color.White, onSurface = Color(0xFF18243B),
    surfaceVariant = Color(0xFFEAF0F8), onSurfaceVariant = Color(0xFF53627C),
    surfaceTint = Color(0xFF285BDA),
    surfaceDim = Color(0xFFEAF0F8), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F9FE),
    surfaceContainer = Color(0xFFF0F4FC), surfaceContainerHigh = Color(0xFFEAF0F8),
    surfaceContainerHighest = Color(0xFFE2E9F5),
    outline = Color(0xFF697A95), outlineVariant = Color(0xFFD6E0F0),
    inverseSurface = Color(0xFF1E1E1E), inverseOnSurface = Color(0xFFF5F5F5),
    inversePrimary = Color(0xFFA8C5FF),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF601410),
)

@Suppress("MagicNumber")
val AgentDarkColors = darkColorScheme(
    primary = Color(0xFFF2F2F2), onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF292929), onPrimaryContainer = Color(0xFFFAFAFA),
    secondary = Color(0xFFAFAFAF), onSecondary = Color(0xFF101010),
    secondaryContainer = Color(0xFF303030), onSecondaryContainer = Color(0xFFFAFAFA),
    tertiary = Color(0xFFF2F2F2), onTertiary = Color(0xFF111111),
    tertiaryContainer = Color(0xFF292929), onTertiaryContainer = Color(0xFFFAFAFA),
    background = Color(0xFF000000), onBackground = Color(0xFFFAFAFA),
    surface = Color(0xFF171717), onSurface = Color(0xFFFAFAFA),
    surfaceVariant = Color(0xFF303030), onSurfaceVariant = Color(0xFFAFAFAF),
    surfaceTint = Color(0xFFF2F2F2),
    surfaceDim = Color(0xFF000000), surfaceBright = Color(0xFF424242),
    surfaceContainerLowest = Color(0xFF000000), surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Color(0xFF171717), surfaceContainerHigh = Color(0xFF212121),
    surfaceContainerHighest = Color(0xFF303030),
    outline = Color(0xFF909090), outlineVariant = Color(0xFF424242),
    inverseSurface = Color(0xFFFAFAFA), inverseOnSurface = Color(0xFF101010),
    inversePrimary = Color(0xFF333333),
    error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
    errorContainer = Color(0xFF601410), onErrorContainer = Color(0xFFF9DEDC),
)

object AgentSpacing {
    val tiny = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val screen = 16.dp
    val roomy = 20.dp
    val large = 24.dp
    val extraLarge = 32.dp
    val section = 40.dp
    val touchTarget = 48.dp
}

// Sizes are the accessible type scale from UI_CONTRACT.md.
@Suppress("MagicNumber")
private val AgentTypography = Typography(
    displaySmall = agentTextStyle(28, FontWeight.Medium),
    headlineMedium = agentTextStyle(24, FontWeight.Medium),
    titleLarge = agentTextStyle(18, FontWeight.Medium),
    bodyLarge = agentTextStyle(16),
    bodyMedium = agentTextStyle(14),
    bodySmall = agentTextStyle(12),
    labelLarge = agentTextStyle(14, FontWeight.Medium),
)

private fun agentTextStyle(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontSize = size.sp,
    lineHeight = (size + 8).sp, fontWeight = weight,
)

private val AgentShapes = Shapes(
    small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun AgentTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) AgentDarkColors else AgentLightColors,
        typography = AgentTypography, shapes = AgentShapes, content = content,
    )
}
