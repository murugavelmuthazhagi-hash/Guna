package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AssistantMode(
    val displayName: String,
    val subtitle: String,
    val defaultSubject: String
) {
    CHAT("AI Chat", "Ask anything with Gemini", "General"),
    STUDY("Study Assistant", "Maths, Science, English & more", "Maths"),
    CODING("Coding Assistant", "Python, HTML, CSS & JS", "Python"),
    VOICE("Voice Assistant", "Speak & listen naturally", "Voice");

    companion object {
        fun fromRaw(raw: String?): AssistantMode =
            entries.firstOrNull { it.name == raw } ?: CHAT
    }
}

enum class TaskCategory(val label: String) {
    PERSONAL("Personal"),
    STUDY("Study"),
    WORK("Work"),
    WELLNESS("Wellness");

    companion object {
        fun fromRaw(raw: String?): TaskCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class ResponseStyle(val label: String, val instruction: String) {
    CONCISE("Concise", "Keep answers crisp, brief, and directly to the point."),
    BALANCED("Balanced", "Give clear, well-structured, friendly answers with helpful examples when useful."),
    DETAILED("Detailed", "Give thorough, step-by-step explanations with examples and key takeaways.")
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val mode: String = AssistantMode.CHAT.name,
    val subject: String = "General",
    val preview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val assistantMode: AssistantMode get() = AssistantMode.fromRaw(mode)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val mode: String = AssistantMode.CHAT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val isUser: Boolean get() = role == "user"
    val assistantMode: AssistantMode get() = AssistantMode.fromRaw(mode)
}

@Keep
@IgnoreExtraProperties
data class PlannerTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val category: String = TaskCategory.PERSONAL.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val dueDateText: String = "Today",
    val dueTimeText: String = "09:00 AM",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val taskCategory: TaskCategory get() = TaskCategory.fromRaw(category)
    val taskPriority: TaskPriority get() = TaskPriority.fromRaw(priority)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
