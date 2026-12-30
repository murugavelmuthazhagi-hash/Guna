package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AssistantMode
import com.example.data.ChatMessage
import com.example.data.ResponseStyle
import com.example.ui.components.CocoErrorBanner
import com.example.ui.components.CocoLogoBadge
import com.example.ui.components.ThinkingDots
import com.example.ui.viewmodel.ChatViewModel
import com.example.voice.VoiceSpeechManager
import kotlin.math.sin

private val VOICE_SUGGESTIONS = listOf(
    "Tell me a calming fun fact",
    "Help me plan a productive afternoon",
    "Explain how rainbows form simply",
    "Give me a 2-minute motivational pep talk"
)

private val SPEECH_RATES = listOf(0.85f to "Slow", 1.0f to "Normal", 1.25f to "Fast")

@Composable
fun VoiceAssistantScreen(
    viewModel: ChatViewModel,
    speechManager: VoiceSpeechManager,
    language: String,
    responseStyle: ResponseStyle,
    autoSpeak: Boolean,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler {
        speechManager.stopListening()
        speechManager.stopSpeaking()
        onBack()
    }

    val context = LocalContext.current
    val chatState by viewModel.uiState.collectAsStateWithLifecycle()
    val isListening by speechManager.isListening.collectAsStateWithLifecycle()
    val isSpeaking by speechManager.isSpeaking.collectAsStateWithLifecycle()
    val rmsLevel by speechManager.rmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by speechManager.partialTranscript.collectAsStateWithLifecycle()
    val activeUtteranceText by speechManager.activeUtteranceText.collectAsStateWithLifecycle()
    val speechRate by speechManager.speechRate.collectAsStateWithLifecycle()

    var voiceError by remember { mutableStateOf<String?>(null) }
    var typedInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    DisposableEffect(Unit) {
        onDispose {
            speechManager.stopListening()
            speechManager.stopSpeaking()
        }
    }

    LaunchedEffect(chatState.messages.size, chatState.streamingText.length, chatState.isGenerating) {
        val count = chatState.messages.size + if (chatState.isGenerating) 1 else 0
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    val sendSpokenPrompt: (String) -> Unit = { spoken ->
        voiceError = null
        viewModel.sendMessage(
            rawPrompt = spoken,
            language = language,
            responseStyle = responseStyle,
            onReplyComplete = { reply ->
                if (autoSpeak) {
                    speechManager.speak(reply, language) { ttsErr ->
                        voiceError = ttsErr
                    }
                }
            }
        )
    }

    val startVoiceCapture: () -> Unit = {
        voiceError = null
        speechManager.startListening(
            languageName = language,
            onResult = sendSpokenPrompt,
            onError = { msg -> voiceError = msg }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            voiceError = "Microphone permission was denied. Allow audio access in settings or type below."
        }
    }

    val idlePulse by rememberInfiniteTransition(label = "orb_pulse").animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val dynamicScale by animateFloatAsState(
        targetValue = when {
            isListening -> 1.02f + (rmsLevel * 0.24f)
            isSpeaking || chatState.isGenerating -> idlePulse
            else -> 1f
        },
        label = "orb_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        speechManager.stopListening()
                        speechManager.stopSpeaking()
                        onBack()
                    },
                    modifier = Modifier.testTag("voice_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                CocoLogoBadge(size = 36.dp, cornerRadius = 11.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.feature_voice),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$language • Native speech & read-aloud",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(
                    onClick = {
                        if (isSpeaking) speechManager.stopSpeaking()
                        onToggleAutoSpeak(!autoSpeak)
                    },
                    modifier = Modifier.testTag("voice_autospeak_toggle")
                ) {
                    Icon(
                        imageVector = if (autoSpeak) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = if (autoSpeak) "Mute auto-speak" else "Enable auto-speak",
                        tint = if (autoSpeak) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(
                    onClick = {
                        speechManager.stopListening()
                        speechManager.stopSpeaking()
                        voiceError = null
                        viewModel.startNewSession(AssistantMode.VOICE, "Voice")
                    },
                    modifier = Modifier.testTag("voice_new_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(R.string.cd_new_chat),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Voice Control Stage (Compact warm cream orb + equalizer + speed pills)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = when {
                        isListening -> "Listening..."
                        chatState.isGenerating -> "COCO is thinking..."
                        isSpeaking -> "Speaking reply..."
                        else -> "Tap the mic and ask anything"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    VoiceWaveformBars(
                        active = isListening || isSpeaking,
                        rmsLevel = if (isListening) rmsLevel else if (isSpeaking) 0.55f else 0f,
                        mirror = false
                    )

                    Box(
                        modifier = Modifier.size(116.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(114.dp)
                                .scale(dynamicScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0f)
                                        )
                                    )
                                )
                        )
                        Surface(
                            modifier = Modifier
                                .size(86.dp)
                                .scale(if (isListening) 1f + rmsLevel * 0.08f else 1f)
                                .clip(CircleShape)
                                .clickable {
                                    when {
                                        isListening -> speechManager.stopListening()
                                        chatState.isGenerating -> viewModel.stopGenerating()
                                        isSpeaking -> speechManager.stopSpeaking()
                                        else -> {
                                            val hasPerm = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPerm) {
                                                startVoiceCapture()
                                            } else {
                                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    }
                                }
                                .testTag("voice_orb_button"),
                            shape = CircleShape,
                            color = if (isListening || chatState.isGenerating) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            shadowElevation = 6.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        isListening || chatState.isGenerating -> Icons.Rounded.Stop
                                        isSpeaking -> Icons.AutoMirrored.Rounded.VolumeUp
                                        else -> Icons.Rounded.Mic
                                    },
                                    contentDescription = if (isListening) {
                                        stringResource(R.string.cd_mic_stop)
                                    } else {
                                        stringResource(R.string.cd_mic_start)
                                    },
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }

                    VoiceWaveformBars(
                        active = isListening || isSpeaking,
                        rmsLevel = if (isListening) rmsLevel else if (isSpeaking) 0.55f else 0f,
                        mirror = true
                    )
                }

                // Live partial transcription pill
                AnimatedVisibility(visible = isListening && partialTranscript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "\"$partialTranscript\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // Playback Speed Selector
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    SPEECH_RATES.forEach { (rate, label) ->
                        val selected = kotlin.math.abs(speechRate - rate) < 0.05f
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { speechManager.setSpeechRate(rate) }
                                .testTag("voice_speed_${label.lowercase()}"),
                            shape = RoundedCornerShape(50),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Voice Transcript History
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (chatState.messages.isEmpty() && !chatState.isGenerating) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 620.dp)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Try saying...",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VOICE_SUGGESTIONS.forEachIndexed { idx, prompt ->
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { sendSpokenPrompt(prompt) }
                                    .testTag("voice_suggestion_$idx"),
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 660.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chatState.messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                        VoiceTurnCard(
                            message = msg,
                            isCurrentlySpeaking = isSpeaking && activeUtteranceText == msg.text,
                            onReplayOrStop = {
                                if (isSpeaking && activeUtteranceText == msg.text) {
                                    speechManager.stopSpeaking()
                                } else {
                                    speechManager.speak(msg.text, language) { ttsErr ->
                                        voiceError = ttsErr
                                    }
                                }
                            }
                        )
                    }
                    if (chatState.isGenerating) {
                        item(key = "voice_streaming_turn") {
                            Surface(
                                shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(0.92f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CocoLogoBadge(size = 22.dp, cornerRadius = 7.dp)
                                        Text(
                                            text = "COCO AI",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (chatState.streamingText.isBlank()) {
                                        ThinkingDots()
                                    } else {
                                        Text(
                                            text = chatState.streamingText,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Error Banner
        val displayError = voiceError ?: chatState.errorMessage
        AnimatedVisibility(visible = !displayError.isNullOrBlank()) {
            CocoErrorBanner(
                message = displayError.orEmpty(),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                onDismiss = {
                    voiceError = null
                    viewModel.dismissError()
                }
            )
        }

        // Typed Voice Fallback Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = typedInput,
                    onValueChange = { typedInput = it },
                    placeholder = { Text("Or type a prompt to hear COCO reply...") },
                    shape = RoundedCornerShape(24.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (typedInput.isNotBlank() && !chatState.isGenerating) {
                                val text = typedInput
                                typedInput = ""
                                sendSpokenPrompt(text)
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_text_input")
                )
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (typedInput.isNotBlank() && !chatState.isGenerating) {
                                val text = typedInput
                                typedInput = ""
                                sendSpokenPrompt(text)
                            }
                        }
                        .testTag("voice_send_button"),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceWaveformBars(
    active: Boolean,
    rmsLevel: Float,
    mirror: Boolean
) {
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val barCount = 4
        for (i in 0 until barCount) {
            val idx = if (mirror) (barCount - 1 - i) else i
            val wave = ((sin(phase + idx * 0.9f) + 1f) / 2f)
            val targetHeight = if (active) {
                (12f + (rmsLevel * 32f * (0.4f + wave * 0.6f))).dp
            } else {
                (10 + idx * 2).dp
            }
            val height by animateDpAsState(targetValue = targetHeight, label = "bar_$i")
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(height)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    )
            )
        }
    }
}

@Composable
private fun VoiceTurnCard(
    message: ChatMessage,
    isCurrentlySpeaking: Boolean,
    onReplayOrStop: () -> Unit
) {
    if (message.isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (isCurrentlySpeaking) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CocoLogoBadge(size = 22.dp, cornerRadius = 7.dp)
                        Text(
                            text = if (isCurrentlySpeaking) "COCO AI • Speaking" else "COCO AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onReplayOrStop,
                    modifier = Modifier.testTag("voice_replay_button")
                ) {
                    Icon(
                        imageVector = if (isCurrentlySpeaking) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = if (isCurrentlySpeaking) {
                            stringResource(R.string.cd_stop_speak)
                        } else {
                            stringResource(R.string.cd_speak)
                        },
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
