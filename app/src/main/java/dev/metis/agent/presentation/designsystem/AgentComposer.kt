package dev.metis.agent.presentation.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import dev.metis.agent.R

@Suppress("CyclomaticComplexMethod") // Rendering supported input/result states.
@Composable
fun AgentComposer(
    value: String, onValueChange: (String) -> Unit, onSubmit: () -> Unit,
    modifier: Modifier = Modifier, state: ComposerState = ComposerState(),
    onMicrophoneClick: (() -> Unit)? = null,
    onCancelVoice: (() -> Unit)? = null,
    onRetryOnline: (() -> Unit)? = null,
    onAdd: (() -> Unit)? = null,
) {
    val canSubmit = state.enabled && state.submissionAvailable &&
        !state.busy && !state.listening && value.isNotBlank()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AgentSpacing.small)) {
        val colors = MaterialTheme.colorScheme
        Surface(modifier = Modifier.liquidGlass(RoundedCornerShape(26.dp)),
            shape = RoundedCornerShape(26.dp), color = Color.Transparent, contentColor = colors.onSurface,
            border = if (state.error != null) BorderStroke(1.dp, colors.error) else null) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (onAdd != null) IconButton(onClick = onAdd, enabled = !state.busy && !state.listening) {
                    Icon(Icons.Default.Add, "Chat tools", Modifier.size(28.dp))
                }
                BasicTextField(
                    value = value, onValueChange = onValueChange,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("composer_input"),
                    enabled = state.enabled && !state.busy && !state.listening,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSubmit) onSubmit() }),
                    decorationBox = { input ->
                        Box(Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text(stringResource(R.string.composer_label),
                                Modifier.align(Alignment.Center), color = colors.onSurfaceVariant)
                            input()
                        }
                    },
                )
                val showVoice = (value.isBlank() || state.listening) && !state.busy
                if (onMicrophoneClick != null && showVoice) {
                    IconButton(onClick = onMicrophoneClick,
                        enabled = state.enabled && !state.finishingVoice,
                        modifier = Modifier.size(48.dp).testTag("voice_button")) {
                        Icon(if (state.listening) MetisIcons.Stop else MetisIcons.Microphone,
                            stringResource(if (state.listening) R.string.action_stop_listening
                            else R.string.action_voice))
                    }
                } else {
                    FilledIconButton(onClick = onSubmit, enabled = canSubmit,
                        shape = CircleShape, modifier = Modifier.size(48.dp).testTag("send_request")) {
                        if (state.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(MetisIcons.Send, stringResource(R.string.action_submit))
                    }
                }
            }
        }
        state.error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.error) }
        VoiceControls(state, onCancelVoice, onRetryOnline)
    }
}

@Composable
private fun VoiceControls(
    state: ComposerState,
    onCancelVoice: (() -> Unit)?,
    onRetryOnline: (() -> Unit)?,
) {
    if (state.listening) {
        Text(stringResource(if (state.finishingVoice) R.string.state_finishing_voice else R.string.state_listening))
        onCancelVoice?.let {
            SecondaryButton(stringResource(R.string.action_cancel_voice), it, Modifier.fillMaxWidth())
        }
    }
    if (state.onlineRetryAvailable) {
        onRetryOnline?.let {
            SecondaryButton(
                label = stringResource(R.string.action_retry_online),
                onClick = it,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
