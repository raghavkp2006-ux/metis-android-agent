@file:Suppress("MagicNumber") // Optical gradient stops and reflection strengths.

package dev.metis.agent.presentation.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** A dark translucent lens with a bright rim and a reflection that follows the finger. */
@Composable
fun Modifier.liquidGlass(shape: Shape): Modifier {
    val pressed = remember { mutableStateOf(false) }
    val position = remember { mutableStateOf(Offset.Zero) }
    val intensity = animateFloatAsState(if (pressed.value) 1f else 0f,
        tween(if (pressed.value) 60 else 330), label = "Glass reflection")
    val rim = remember {
        Brush.linearGradient(
            0f to Color(0x78FFFFFF), 0.16f to Color(0x3DFFFFFF),
            0.43f to Color(0x1BFFFFFF), 0.70f to Color(0x22FFFFFF),
            0.94f to Color(0x48FFFFFF), 1f to Color(0x70FFFFFF),
        )
    }
    return clip(shape).border(1.dp, rim, shape)
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                position.value = down.position
                pressed.value = true
                try {
                    do {
                        val point = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (point != null) position.value = point.position
                    } while (point?.pressed == true)
                } finally {
                    pressed.value = false
                }
            }
        }
        .drawWithCache {
            val body = Brush.verticalGradient(
                0f to Color(0xCF434343), 0.12f to Color(0xD6343434),
                0.54f to Color(0xE4272727), 0.87f to Color(0xDE202020),
                1f to Color(0xCE3C3C3C),
            )
            val glint = Brush.radialGradient(listOf(Color(0x29FFFFFF), Color.Transparent),
                Offset(size.width * 0.18f, -size.height * 0.28f), size.height * 0.8f)
            val reflection = Brush.radialGradient(listOf(Color(0x1EFFFFFF), Color.Transparent),
                Offset(size.width * 0.86f, size.height * 1.22f), size.height * 0.93f)
            onDrawBehind {
                drawRect(body)
                drawRect(glint)
                drawRect(reflection)
                if (intensity.value > 0f) {
                    drawRect(Brush.radialGradient(listOf(Color(0x42FFFFFF), Color.Transparent),
                        position.value, 88.dp.toPx()), alpha = intensity.value)
                }
            }
        }
}
