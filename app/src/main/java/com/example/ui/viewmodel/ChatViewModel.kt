package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AssistantMode
import com.example.data.ChatMessage
import com.example.data.CocoAiRepository
import com.example.data.FirestoreRepository
import com.example.data.ResponseStyle
import com.example.data.friendlyFirestoreMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"

data class ChatUiState(
    val mode: AssistantMode = AssistantMode.CHAT,
    val subject: String = AssistantMode.CHAT.defaultSubject,
    val conversationId: String? = null,
    val conversationTitle: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val streamingText: String = "",
    val isLoadingHistory: Boolean = false,
    val isGenerating: Boolean = false,
    val errorMessage: String? = null,
    val saveWarning: String? = null,
    val lastCompletedReply: String? = null
)

class ChatViewModel(
    private val aiRepository: CocoAiRepository,
    private val firestoreRepository: FirestoreRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    fun openSession(mode: AssistantMode, subject: String, conversationId: String?) {
        val current = _uiState.value
        if (conversationId != null && conversationId == current.conversationId) {
            return
        }
        generationJob?.cancel()

        if (conversationId == null) {
            _uiState.value = ChatUiState(
                mode = mode,
                subject = subject.ifBlank { mode.defaultSubject },
                conversationId = null
            )
            return
        }

        _uiState.value = ChatUiState(
            mode = mode,
            subject = subject.ifBlank { mode.defaultSubject },
            conversationId = conversationId,
            isLoadingHistory = true
        )

        viewModelScope.launch {
            val result = firestoreRepository.loadMessagesOnce(conversationId)
            result.onSuccess { loaded ->
                _uiState.update { state ->
                    if (state.conversationId == conversationId) {
                        state.copy(messages = loaded, isLoadingHistory = false)
                    } else state
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        isLoadingHistory = false,
                        errorMessage = friendlyFirestoreMessage(err, "Unable to load this conversation.")
                    )
                }
            }
        }
    }

    fun startNewSession(mode: AssistantMode, subject: String = mode.defaultSubject) {
        generationJob?.cancel()
        _uiState.value = ChatUiState(
            mode = mode,
            subject = subject
        )
    }

    fun selectSubject(subject: String) {
        _uiState.update { it.copy(subject = subject) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, saveWarning = null) }
    }

    fun consumeLastCompletedReply() {
        _uiState.update { it.copy(lastCompletedReply = null) }
    }

    fun sendMessage(
        rawPrompt: String,
        language: String,
        responseStyle: ResponseStyle,
        onReplyComplete: ((String) -> Unit)? = null
    ) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _uiState.value.isGenerating) return

        val snapshotState = _uiState.value
        val previousMessages = snapshotState.messages
        val mode = snapshotState.mode
        val subject = snapshotState.subject
        val userMsg = ChatMessage(
            id = "local_u_${System.currentTimeMillis()}",
            role = "user",
            text = prompt,
            mode = mode.name
        )

        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                streamingText = "",
                isGenerating = true,
                errorMessage = null,
                saveWarning = null
            )
        }

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            var activeConvId = snapshotState.conversationId
            var generatedTitle = snapshotState.conversationTitle

            // Ensure conversation doc exists in Firestore
            if (activeConvId == null) {
                val title = prompt.replace("\n", " ").take(48).ifBlank { "New Chat" }
                generatedTitle = title
                val created = firestoreRepository.createConversation(
                    title = title,
                    mode = mode,
                    subject = subject,
                    initialPreview = prompt.take(120)
                )
                created.onSuccess { newId ->
                    activeConvId = newId
                    _uiState.update { it.copy(conversationId = newId, conversationTitle = title) }
                }.onFailure { err ->
                    Log.w(TAG, "Could not create conversation doc", err)
                    _uiState.update {
                        it.copy(saveWarning = friendlyFirestoreMessage(err, "Chat will continue, though history could not be saved."))
                    }
                }
            }

            // Persist user turn if conversation exists
            val userMsgCount = previousMessages.size + 1
            activeConvId?.let { cid ->
                firestoreRepository.appendMessageAndUpdateConversation(
                    conversationId = cid,
                    role = "user",
                    text = prompt,
                    mode = mode,
                    newMessageCount = userMsgCount,
                    updatedTitle = if (previousMessages.isEmpty()) generatedTitle else null
                ).onFailure { err ->
                    Log.w(TAG, "Failed saving user message", err)
                }
            }

            // Stream Gemini AI response via Firebase AI Logic
            try {
                val replyText = aiRepository.streamChatReply(
                    mode = mode,
                    subject = subject,
                    language = language,
                    style = responseStyle,
                    historyMessages = previousMessages,
                    userPrompt = prompt,
                    onPartialText = { partial ->
                        _uiState.update { it.copy(streamingText = partial) }
                    }
                ).trim()

                if (replyText.isBlank()) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = "",
                            errorMessage = "Gemini returned an empty response. Please try asking in a slightly different way."
                        )
                    }
                    return@launch
                }

                val modelMsg = ChatMessage(
                    id = "local_m_${System.currentTimeMillis()}",
                    role = "model",
                    text = replyText,
                    mode = mode.name
                )

                _uiState.update {
                    it.copy(
                        messages = it.messages + modelMsg,
                        streamingText = "",
                        isGenerating = false,
                        lastCompletedReply = replyText
                    )
                }

                activeConvId?.let { cid ->
                    firestoreRepository.appendMessageAndUpdateConversation(
                        conversationId = cid,
                        role = "model",
                        text = replyText,
                        mode = mode,
                        newMessageCount = userMsgCount + 1
                    ).onFailure { err ->
                        _uiState.update {
                            it.copy(saveWarning = friendlyFirestoreMessage(err, "Reply received, but saving to history failed."))
                        }
                    }
                }

                onReplyComplete?.invoke(replyText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini streaming failed", e)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        errorMessage = aiRepository.friendlyAiError(e)
                    )
                }
            }
        }
    }

    fun stopGenerating() {
        generationJob?.cancel()
        val partial = _uiState.value.streamingText.trim()
        if (partial.isNotEmpty()) {
            val stoppedMsg = ChatMessage(
                id = "local_m_${System.currentTimeMillis()}",
                role = "model",
                text = partial,
                mode = _uiState.value.mode.name
            )
            _uiState.update {
                it.copy(
                    messages = it.messages + stoppedMsg,
                    streamingText = "",
                    isGenerating = false
                )
            }
        } else {
            _uiState.update { it.copy(isGenerating = false, streamingText = "") }
        }
    }

    companion object {
        fun provideFactory(
            aiRepository: CocoAiRepository,
            firestoreRepository: FirestoreRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChatViewModel(aiRepository, firestoreRepository) }
        }
    }
}
