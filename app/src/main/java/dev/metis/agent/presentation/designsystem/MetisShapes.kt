@file:Suppress("MagicNumber") // Spacing, radii, elevation, and motion tokens from the Phase 0 design spec.

package dev.metis.agent.presentation.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class MetisSpacingScale(
    val micro: Dp = 2.dp,
    val tiny: Dp = 4.dp,
    val small: Dp = 8.dp,
    val medium: Dp = 12.dp,
    val screen: Dp = 16.dp,
    val roomy: Dp = 20.dp,
    val large: Dp = 24.dp,
    val extraLarge: Dp = 32.dp,
    val section: Dp = 40.dp,
    val touchTarget: Dp = 48.dp,
    val composerMin: Dp = 52.dp,
    val tabBarHeight: Dp = 76.dp,
    val drawerWidth: Dp = 300.dp,
    val maxChatWidth: Dp = 760.dp,
    val maxWorkspaceWidth: Dp = 1080.dp,
)

@Immutable
data class MetisRadiiScale(
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val composer: Dp = 28.dp,
)

@Immutable
data class MetisElevationScale(
    val flat: Dp = 0.dp,
    val card: Dp = 0.dp,
    val floating: Dp = 2.dp,
    val modal: Dp = 4.dp,
)

@Immutable
data class MetisMotionScale(
    val instantMs: Int = 0,
    val fastMs: Int = 120,
    val standardMs: Int = 200,
    val emphasizedMs: Int = 280,
    val pulseMs: Int = 1600,
)

val MetisSpacing = MetisSpacingScale()
val MetisRadii = MetisRadiiScale()
val MetisElevation = MetisElevationScale()
val MetisMotion = MetisMotionScale()

val MetisShapes = Shapes(
    small = RoundedCornerShape(MetisRadii.md),
    medium = RoundedCornerShape(MetisRadii.md),
    large = RoundedCornerShape(MetisRadii.lg),
    extraLarge = RoundedCornerShape(MetisRadii.xl),
)

internal val LocalMetisSpacing = staticCompositionLocalOf { MetisSpacing }
internal val LocalMetisRadii = staticCompositionLocalOf { MetisRadii }
internal val LocalMetisElevation = staticCompositionLocalOf { MetisElevation }
internal val LocalMetisMotion = staticCompositionLocalOf { MetisMotion }
