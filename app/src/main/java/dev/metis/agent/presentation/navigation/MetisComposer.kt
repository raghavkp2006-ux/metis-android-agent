package dev.metis.agent.presentation.navigation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.metis.agent.R
import dev.metis.agent.domain.agent.InputSource
import dev.metis.agent.platform.AndroidVoiceInput
import dev.metis.agent.platform.VoiceInputMessage
import dev.metis.agent.platform.VoiceInputPhase
import dev.metis.agent.platform.VoiceRuntime
import dev.metis.agent.presentation.designsystem.AgentComposer
import dev.metis.agent.presentation.designsystem.ComposerState

@Composable
internal fun MetisComposer(
    draftState: MutableState<String>,
    draft: String,
    onDraft: (String) -> Unit,
    request: RequestUiState,
    onSubmit: (InputSource) -> Unit,
    onAdd: () -> Unit,
    showVoicePurpose: MutableState<Boolean>,
) {
    val context = LocalContext.current
    val currentOnDraft = rememberUpdatedState(onDraft)
    val level = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val partial = remember { mutableStateOf("") }
    val voicePhase = remember { mutableStateOf(VoiceInputPhase.IDLE) }
    val voiceMessage = remember { mutableStateOf<String?>(null) }
    val onlineRetryAvailable = remember { mutableStateOf(false) }
    val source = remember { mutableStateOf(InputSource.TEXT) }
    val lastTranscript = remember { mutableStateOf<String?>(null) }
    val originalDraft = remember { mutableStateOf("") }
    val originalSource = remember { mutableStateOf(InputSource.TEXT) }
    val controller = remember(context) {
        AndroidVoiceInput(
            context,
            onTranscript = { transcript ->
                source.value = InputSource.VOICE
                val bounded = transcript.take(ShellViewModel.MAX_DRAFT_LENGTH)
                partial.value = bounded
                lastTranscript.value = bounded
                draftState.value = bounded
                currentOnDraft.value(bounded)
                onlineRetryAvailable.value = false
                voiceMessage.value = if (transcript.length > ShellViewModel.MAX_DRAFT_LENGTH) {
                    context.getString(R.string.voice_transcript_too_long)
                } else null
            },
            onLevel = { level.floatValue = it },
            onPhaseChanged = {
                level.floatValue = 0f
                if (it == VoiceInputPhase.LISTENING) partial.value = ""
                voicePhase.value = it
            },
            onMessage = { message ->
                onlineRetryAvailable.value = message == VoiceInputMessage.ONLINE_FALLBACK_AVAILABLE
                voiceMessage.value = context.getString(message.resourceId())
            },
        )
    }
    DisposableEffect(controller) { onDispose { controller.close() } }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            voiceMessage.value = null
            controller.start(VoiceRuntime.onlineFallbackAllowed(context))
        } else {
            voiceMessage.value = context.getString(R.string.voice_permission_denied)
        }
    }
    fun startAfterDisclosure() {
        showVoicePurpose.value = false
        originalDraft.value = draftState.value
        originalSource.value = source.value
        voiceMessage.value = null
        onlineRetryAvailable.value = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) {
                    controller.start(VoiceRuntime.onlineFallbackAllowed(context))
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(request.sessionId) {
        controller.cancel()
        voiceMessage.value = null
        source.value = InputSource.TEXT
        lastTranscript.value = null
        onlineRetryAvailable.value = false
        showVoicePurpose.value = false
    }
    SyncDraft(draft, draftState, onDraft, lastTranscript, source)
    fun cancelVoice() {
        controller.cancel()
        draftState.value = originalDraft.value
        currentOnDraft.value(originalDraft.value)
        source.value = originalSource.value
        lastTranscript.value = if (originalSource.value == InputSource.VOICE) originalDraft.value else null
        voiceMessage.value = null
        onlineRetryAvailable.value = false
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (voicePhase.value != VoiceInputPhase.IDLE) cancelVoice()
    }
    AgentComposer(
        onAdd = onAdd,
        value = draftState.value,
        onValueChange = { value ->
            source.value = InputSource.TEXT
            voiceMessage.value = null
            onlineRetryAvailable.value = false
            draftState.value = value.take(ShellViewModel.MAX_DRAFT_LENGTH)
        },
        onSubmit = {
            // Sync the live text before the shell validates and submits the request.
            currentOnDraft.value(draftState.value)
            onSubmit(source.value)
        },
        state = ComposerState(
            busy = request.queueFull || request.accepting,
            listening = voicePhase.value != VoiceInputPhase.IDLE,
            finishingVoice = voicePhase.value == VoiceInputPhase.FINISHING,
            onlineRetryAvailable = onlineRetryAvailable.value,
            error = voiceMessage.value,
        ),
        onMicrophoneClick = {
            if (voicePhase.value == VoiceInputPhase.LISTENING) controller.stop()
            else showVoicePurpose.value = true
        },
        onCancelVoice = ::cancelVoice,
        onRetryOnline = {
            onlineRetryAvailable.value = false
            voiceMessage.value = null
            controller.start(
                onlineFallbackAllowed = VoiceRuntime.onlineFallbackAllowed(context),
                forceOnline = true,
            )
        },
    )
    if (showVoicePurpose.value || voicePhase.value != VoiceInputPhase.IDLE) {
        val close = {
            showVoicePurpose.value = false
            if (voicePhase.value != VoiceInputPhase.IDLE) cancelVoice()
        }
        VoiceScreen(
            phase = voicePhase.value, level = level, transcript = partial.value,
            onlineAllowed = VoiceRuntime.onlineFallbackAllowed(context),
            onStart = ::startAfterDisclosure, onStop = controller::stop, onClose = close,
            onTools = { close(); onAdd() },
        )
    }
}

private fun VoiceInputMessage.resourceId(): Int = when (this) {
    VoiceInputMessage.MICROPHONE_PERMISSION_REQUIRED -> R.string.voice_permission_denied
    VoiceInputMessage.OFFLINE_UNAVAILABLE -> R.string.voice_offline_unavailable
    VoiceInputMessage.NO_PROVIDER -> R.string.voice_no_provider
    VoiceInputMessage.NO_RESULT -> R.string.voice_no_result
    VoiceInputMessage.RECOGNITION_FAILED -> R.string.voice_recognition_failed
    VoiceInputMessage.ONLINE_FALLBACK_AVAILABLE -> R.string.voice_online_retry_available
}

@Composable
private fun SyncDraft(
    draft: String,
    draftState: MutableState<String>,
    onDraft: (String) -> Unit,
    lastTranscript: MutableState<String?>,
    source: MutableState<InputSource>,
) {
    val currentExternalDraft = rememberUpdatedState(draft)
    val currentOnDraft = rememberUpdatedState(onDraft)
    val lastExternalDraft = remember { mutableStateOf(draft) }
    LaunchedEffect(draft) {
        if (draft != lastExternalDraft.value) {
            // Workspace shortcuts and reset can replace a draft without typing in the field.
            lastExternalDraft.value = draft
            if (draft != draftState.value) draftState.value = draft
            if (draft != lastTranscript.value) source.value = InputSource.TEXT
        }
    }
    LaunchedEffect(Unit) {
        // A locally restored draft can be newer than the ViewModel snapshot after process death.
        if (draftState.value != currentExternalDraft.value) currentOnDraft.value(draftState.value)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        // Typing stays local to the composer; the shell state is only updated when leaving or sending.
        if (draftState.value != currentExternalDraft.value) currentOnDraft.value(draftState.value)
    }
}
