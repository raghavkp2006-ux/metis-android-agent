@file:Suppress("MatchingDeclarationName") // Theme entry point co-locates AgentSpacing for compatibility.

package dev.metis.agent.presentation.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

object AgentSpacing {
    val tiny = MetisSpacing.tiny
    val small = MetisSpacing.small
    val medium = MetisSpacing.medium
    val screen = MetisSpacing.screen
    val roomy = MetisSpacing.roomy
    val large = MetisSpacing.large
    val extraLarge = MetisSpacing.extraLarge
    val section = MetisSpacing.section
    val touchTarget = MetisSpacing.touchTarget
}

val MaterialTheme.metisColors: MetisColors
    @Composable @ReadOnlyComposable get() = LocalMetisColors.current

val MaterialTheme.metisText: MetisTextExtensions
    @Composable @ReadOnlyComposable get() = LocalMetisTextExtensions.current

val MaterialTheme.metisSpacing: MetisSpacingScale
    @Composable @ReadOnlyComposable get() = LocalMetisSpacing.current

val MaterialTheme.metisRadii: MetisRadiiScale
    @Composable @ReadOnlyComposable get() = LocalMetisRadii.current

val MaterialTheme.metisElevation: MetisElevationScale
    @Composable @ReadOnlyComposable get() = LocalMetisElevation.current

val MaterialTheme.metisMotion: MetisMotionScale
    @Composable @ReadOnlyComposable get() = LocalMetisMotion.current

/** Dark-first METIS theme; light mode toggle ships in a later phase after dark rollout completes. */
@Composable
fun AgentTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val semanticColors = if (darkTheme) MetisDarkColors else MetisLightColors
    CompositionLocalProvider(
        LocalMetisColors provides semanticColors,
        LocalMetisTextExtensions provides MetisTextDefaults,
        LocalMetisSpacing provides MetisSpacing,
        LocalMetisRadii provides MetisRadii,
        LocalMetisElevation provides MetisElevation,
        LocalMetisMotion provides MetisMotion,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) AgentDarkColors else AgentLightColors,
            typography = MetisTypography,
            shapes = MetisShapes,
            content = content,
        )
    }
}
