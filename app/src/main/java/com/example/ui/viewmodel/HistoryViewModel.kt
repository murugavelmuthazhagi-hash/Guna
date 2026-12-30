package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AssistantMode
import com.example.data.Conversation
import com.example.data.FirestoreRepository
import com.example.data.UiState
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val repository: FirestoreRepository
) : ViewModel() {

    val conversationsState: StateFlow<UiState<List<Conversation>>> = repository.observeConversations()
        .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(friendlyFirestoreMessage(root, "Could not load chat history.")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _selectedMode = MutableStateFlow<AssistantMode?>(null)
    val selectedMode: StateFlow<AssistantMode?> = _selectedMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun selectMode(mode: AssistantMode?) {
        _selectedMode.value = mode
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun deleteConversation(conversationId: String) {
        if (conversationId.isBlank()) return
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess { _actionMessage.value = "Conversation deleted." }
                .onFailure { err ->
                    _actionMessage.value = friendlyFirestoreMessage(err, "Could not delete conversation.")
                }
        }
    }

    companion object {
        fun provideFactory(repository: FirestoreRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HistoryViewModel(repository) }
            }
    }
}
