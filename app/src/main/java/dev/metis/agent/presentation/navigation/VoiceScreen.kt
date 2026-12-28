@file:Suppress("MagicNumber") // Voice screen spacing, particle positions and motion timing.

package dev.metis.agent.presentation.navigation

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.metis.agent.R
import dev.metis.agent.platform.VoiceInputPhase
import dev.metis.agent.presentation.designsystem.MetisIcons
import kotlin.math.sin

@Composable
internal fun VoiceScreen(
    phase: VoiceInputPhase, level: FloatState, transcript: String, onlineAllowed: Boolean,
    onStart: () -> Unit, onStop: () -> Unit, onClose: () -> Unit, onTools: () -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    val motion = remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val clock = remember { mutableFloatStateOf(0f) }
    val volume = animateFloatAsState(if (motion) level.floatValue else 0f, tween(120), label = "Voice level")
    var snow by remember { mutableStateOf(true) }
    var captions by remember { mutableStateOf(true) }
    val preview = phase == VoiceInputPhase.IDLE
    val listening = phase == VoiceInputPhase.LISTENING
    LaunchedEffect(motion) {
        if (motion) {
            val start = withInfiniteAnimationFrameNanos { it }
            while (true) withInfiniteAnimationFrameNanos { now -> clock.floatValue = (now - start) / 1_000_000_000f }
        }
    }
    Dialog(onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().testTag("voice_screen"), color = Color.Black, contentColor = Color.White) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
                val diameter = minOf(maxWidth * 0.73f, maxHeight * 0.42f, 380.dp)
                val compact = maxHeight < 600.dp
                val controls = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                VoiceOrb(clock, volume, Modifier.align(Alignment.Center)
                    .offset(y = if (preview && compact) (-36).dp else 0.dp)
                    .size(diameter).testTag("voice_orb"))
                Row(Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    VoicePill {
                        IconButton(onClick = onTools) { Icon(Icons.Default.Menu, "Chat tools") }
                    }
                    Box {
                        VoicePill {
                            IconToggleButton(checked = captions, onCheckedChange = { captions = it },
                                modifier = Modifier.semantics { contentDescription = "Show transcript" }) {
                                Text("CC", color = if (captions) Color.White else Color.Gray,
                                    style = MaterialTheme.typography.labelLarge)
                            }
                            IconToggleButton(checked = snow, onCheckedChange = { snow = it },
                                modifier = Modifier.semantics { contentDescription = "Snow effect" }) {
                                Snowflake(if (snow) Color.White else Color.Gray)
                            }
                        }
                        if (snow) Snow(clock, Modifier.align(Alignment.TopCenter))
                    }
                }
                if (preview) {
                    Column(controls.fillMaxWidth().heightIn(max = if (compact) maxHeight * 0.43f else maxHeight * 0.33f)
                        .background(Color.Black.copy(alpha = 0.92f)).verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.voice_purpose_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        val purpose = if (onlineAllowed) R.string.voice_purpose_online
                        else R.string.voice_purpose_offline
                        Text(stringResource(purpose),
                            color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = onClose) { Text(stringResource(R.string.action_not_now)) }
                            Button(onClick = onStart) { Text(stringResource(R.string.action_continue)) }
                        }
                    }
                } else {
                    Row(controls.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        VoicePill(Modifier.weight(1f)) {
                            IconButton(onClick = onTools) { Icon(Icons.Default.Add, "Chat tools") }
                            Text(voiceCaption(listening, captions, transcript),
                                Modifier.weight(1f).padding(end = 12.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                                color = Color.LightGray, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                        }
                        VoicePill {
                            IconButton(onClick = onStop, enabled = listening,
                                modifier = Modifier.size(52.dp).testTag("voice_stop")) {
                                Icon(MetisIcons.Stop, stringResource(R.string.action_stop_listening))
                            }
                        }
                        FilledIconButton(onClick = onClose, modifier = Modifier.size(52.dp).testTag("voice_cancel")) {
                            Icon(Icons.Default.Close, stringResource(R.string.action_cancel_voice),
                                Modifier.size(30.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Surface(modifier, shape = CircleShape, color = Color(0xFF303030), contentColor = Color.White,
        border = BorderStroke(1.dp, Color(0xFF454545))) {
        Row(verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
private fun Snowflake(ink: Color) {
    Canvas(Modifier.size(20.dp)) {
        repeat(6) { i ->
            rotate(i * 60f) {
                val tip = Offset(center.x, 1.dp.toPx())
                drawLine(ink, center, tip, 1.6.dp.toPx(), StrokeCap.Round)
                for (side in listOf(-1, 1)) {
                    drawLine(ink, Offset(center.x, 5.dp.toPx()),
                        Offset(center.x + side * 3.dp.toPx(), 2.dp.toPx()), 1.4.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun Snow(clock: FloatState, modifier: Modifier) {
    Canvas(modifier.size(90.dp, 6.dp)) {
        val t = clock.floatValue
        repeat(64) { i ->
            val x = ((i * 37) % 97) / 97f
            val drift = if (i < 20) (t * (0.34f + (i % 4) * 0.06f) + x) % 1f else 1f
            val y = (1f - drift) * 26f
            val radius = (0.65f + (i % 6) * 0.32f).dp.toPx()
            val point = Offset(x * size.width + sin(t + i) * 2.dp.toPx(),
                (sin(i * 4f) + 5f * (2 * x - 1) * (2 * x - 1) - y).dp.toPx())
            drawCircle(Color.White.copy(alpha = 0.17f * drift), radius * 1.5f, point)
            drawCircle(Color.White.copy(alpha = 0.84f * drift), radius, point)
        }
    }
}

private fun voiceCaption(listening: Boolean, captions: Boolean, transcript: String) = when {
    !listening -> "Finishing\u2026"
    captions && transcript.isNotBlank() -> transcript
    else -> "Listening\u2026"
}
