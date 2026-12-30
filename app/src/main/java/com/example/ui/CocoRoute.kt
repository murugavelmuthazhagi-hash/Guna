package com.example.ui

import com.example.data.AssistantMode

sealed interface CocoRoute {
    data object Home : CocoRoute
    data class Chat(
        val mode: AssistantMode = AssistantMode.CHAT,
        val subject: String = mode.defaultSubject,
        val conversationId: String? = null
    ) : CocoRoute
    data object Voice : CocoRoute
    data object ImageCreator : CocoRoute
    data object Planner : CocoRoute
    data object History : CocoRoute
    data object Settings : CocoRoute
}
