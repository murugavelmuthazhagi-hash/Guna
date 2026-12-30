package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "CocoAiRepository"
private const val PRIMARY_TEXT_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_TEXT_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"

private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class ImageAspectOption(val label: String, val ratio: AspectRatio) {
    SQUARE("1:1 Square", AspectRatio.SQUARE_1x1),
    LANDSCAPE("16:9 Wide", AspectRatio.LANDSCAPE_16x9),
    PORTRAIT("9:16 Tall", AspectRatio.PORTRAIT_9x16)
}

class CocoAiRepository {

    private fun buildSystemPrompt(
        mode: AssistantMode,
        subject: String,
        language: String,
        style: ResponseStyle
    ): String {
        val rolePrompt = when (mode) {
            AssistantMode.CHAT ->
                "You are COCO AI ('Your AI. Your World.'), a warm, thoughtful, beginner-friendly personal AI assistant."
            AssistantMode.STUDY ->
                "You are COCO AI's Study Assistant, specializing in $subject. Teach step-by-step with clear definitions, worked examples, formulas when helpful, and an encouraging quick practice prompt."
            AssistantMode.CODING ->
                "You are COCO AI's Coding Assistant, specializing in $subject (Python, HTML, CSS, JavaScript). Provide clean, runnable code inside triple-backtick code blocks, explain each part simply for beginners, and point out common mistakes."
            AssistantMode.VOICE ->
                "You are COCO AI's Voice Assistant. Answer naturally in conversational spoken sentences without heavy markdown, tables, or emojis so your reply sounds pleasant when read aloud."
        }
        return "$rolePrompt Always respond in $language. ${style.instruction}"
    }

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemInstructionText)
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatReply(
        mode: AssistantMode,
        subject: String,
        language: String,
        style: ResponseStyle,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        onPartialText: (String) -> Unit
    ): String {
        val systemPrompt = buildSystemPrompt(mode, subject, language, style)
        val primary = createTextModel(PRIMARY_TEXT_MODEL, ThinkingLevel.LOW, systemPrompt)
        val fallback = createTextModel(FALLBACK_TEXT_MODEL, ThinkingLevel.MINIMAL, systemPrompt)

        val history: List<Content> = historyMessages.takeLast(16).map { msg ->
            content(role = if (msg.isUser) "user" else "model") {
                text(msg.text)
            }
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generateImage(
        prompt: String,
        aspectOption: ImageAspectOption
    ): Bitmap? {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspectOption.ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = config
        )

        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(prompt.trim())
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image
        }
    }

    fun friendlyAiError(e: Exception): String {
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        return when {
            e is TimeoutCancellationException ->
                "COCO took a little too long to respond. Please check your connection and try again."
            e is QuotaExceededException || "quota" in lower || "429" in lower ->
                "AI quota or rate limit reached right now. Please try again shortly."
            "app check" in lower || "403" in lower ->
                "App attestation error (403). Please ensure Firebase App Check is verified for this build."
            "billing" in lower || "blaze" in lower ->
                "Image creation requires the Firebase Blaze plan on this project."
            msg.isNotBlank() -> msg
            else -> "Something went wrong while connecting to Gemini. Please try again."
        }
    }
}
