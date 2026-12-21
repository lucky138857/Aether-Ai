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
import com.google.firebase.ai.type.Schema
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
import org.json.JSONObject

private const val TAG = "AiEngine"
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

class AiEngine {

    private fun buildTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemText: String? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemText?.let { content { text(it) } }
    )

    private val chatSystemPrompt =
        "You are Aether AI, a crisp, helpful, premium AI assistant. " +
            "Respond naturally in the user's preferred language (English, Hindi, or Hinglish). " +
            "Use clean Markdown formatting and fenced code blocks with language tags when showing code."

    private val primaryChatModel by lazy {
        buildTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, chatSystemPrompt)
    }

    private val fallbackChatModel by lazy {
        buildTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, chatSystemPrompt)
    }

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Clear multiple choice question"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 answer options"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index of the correct option (0 to 3)"),
                        "explanation" to Schema.string(description = "Brief explanation of why the answer is right")
                    )
                ),
                description = "List of 5 quiz questions based strictly on the document"
            )
        )
    )

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "shots" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "shotNumber" to Schema.integer(description = "Sequential shot index starting at 1"),
                        "timeRange" to Schema.string(description = "Timecode range like 0:00-0:04"),
                        "visualPrompt" to Schema.string(description = "Detailed visual generation prompt for this frame"),
                        "cameraMove" to Schema.string(description = "Camera framing and movement"),
                        "voiceover" to Schema.string(description = "Concise narration or sound cue")
                    )
                ),
                description = "Sequential video storyboard shots"
            )
        )
    )

    private fun jsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryQuizModel by lazy { jsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, quizSchema) }
    private val fallbackQuizModel by lazy { jsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, quizSchema) }

    private val primaryStoryboardModel by lazy { jsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, storyboardSchema) }
    private val fallbackStoryboardModel by lazy { jsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, storyboardSchema) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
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
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChat(
        modelOption: AiModelOption,
        history: List<ChatMessage>,
        userPrompt: String,
        languageMode: String,
        attachment: AttachedDoc?,
        onChunk: (String) -> Unit
    ): String {
        val langNote = when (languageMode) {
            "Hindi" -> "[Reply strictly in Hindi (Devanagari script).]\n"
            "Hinglish" -> "[Reply naturally in Hinglish (Hindi written in English script).]\n"
            else -> ""
        }
        val historyContents: List<Content> = history.takeLast(14).map { msg ->
            val role = if (msg.role == "model") "model" else "user"
            content(role) { text(msg.text) }
        }
        val promptContent = content("user") {
            if (attachment?.bitmap != null) {
                image(attachment.bitmap)
            }
            if (attachment?.pdfBytes != null && attachment.pdfBytes.size <= 18 * 1024 * 1024) {
                inlineData(attachment.pdfBytes, attachment.mimeType.ifBlank { "application/pdf" })
            }
            val docText = attachment?.textContent?.takeIf { it.isNotBlank() }?.let {
                "\n\n--- Attached File (${attachment.name}) ---\n${it.take(30_000)}\n---\n\n"
            }.orEmpty()
            text(langNote + docText + userPrompt)
        }

        val streamBlock: suspend (GenerativeModel) -> String = { model ->
            val chat = model.startChat(history = historyContents)
            val buffer = StringBuilder()
            chat.sendMessageStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }

        return if (modelOption == AiModelOption.FLASH_LITE) {
            withTimeout(FALLBACK_TIMEOUT_MS) { streamBlock(fallbackChatModel) }
        } else {
            runWithFallback(primaryChatModel, fallbackChatModel, streamBlock)
        }
    }

    suspend fun streamCodeAssistant(
        language: String,
        mode: String,
        promptOrCode: String,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            You are an expert software engineer.
            Language: $language
            Task: $mode
            Provide clean, production-quality, well-commented code using fenced Markdown code blocks (```$language) plus a concise explanation of key parts and edge cases.

            User Input:
            $promptOrCode
        """.trimIndent()
        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun streamDocumentTask(
        docs: List<AttachedDoc>,
        task: String,
        customQuestion: String,
        onChunk: (String) -> Unit
    ): String {
        val instruction = when (task) {
            "Summarize" -> "Write a sharp executive summary with key bullet points."
            "Key Notes" -> "Extract structured revision notes with headings and clear takeaways."
            "Explain Simply" -> "Explain the hardest concepts in simple everyday language (English + crisp Hinglish cues if helpful)."
            "Key Facts" -> "Extract dates, numbers, definitions, formulas, and action items."
            else -> "Answer the user's question accurately using only the uploaded document(s): $customQuestion"
        }
        val payload = content("user") {
            docs.forEach { doc ->
                if (doc.pdfBytes != null && doc.pdfBytes.size <= 18 * 1024 * 1024) {
                    inlineData(doc.pdfBytes, doc.mimeType.ifBlank { "application/pdf" })
                }
                if (!doc.textContent.isNullOrBlank()) {
                    text("--- Document: ${doc.name} ---\n${doc.textContent.take(25_000)}\n---\n")
                }
            }
            text(instruction)
        }
        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(payload).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateDocumentQuiz(docs: List<AttachedDoc>): List<QuizQuestion> {
        val payload = content("user") {
            docs.forEach { doc ->
                if (doc.pdfBytes != null && doc.pdfBytes.size <= 18 * 1024 * 1024) {
                    inlineData(doc.pdfBytes, doc.mimeType.ifBlank { "application/pdf" })
                }
                if (!doc.textContent.isNullOrBlank()) {
                    text("--- Document: ${doc.name} ---\n${doc.textContent.take(25_000)}\n---\n")
                }
            }
            text("Generate 5 clear multiple-choice quiz questions based on the document(s) above. Each question must have exactly 4 options and a valid correctIndex (0..3).")
        }
        val jsonText = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(payload).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Empty quiz response received.")
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("questions")
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val optsArr = obj.getJSONArray("options")
            val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
            QuizQuestion(
                question = obj.getString("question"),
                options = opts,
                correctIndex = obj.optInt("correctIndex", 0).coerceIn(0, (opts.size - 1).coerceAtLeast(0)),
                explanation = obj.optString("explanation", "")
            )
        }
    }

    suspend fun generateStoryboard(
        prompt: String,
        style: String,
        durationSeconds: Int,
        aspectRatio: String
    ): List<StoryboardShot> {
        val shotCount = (durationSeconds / 4).coerceIn(3, 8)
        val request = """
            Create a $shotCount-shot AI video storyboard totaling about $durationSeconds seconds.
            Visual style: $style. Aspect ratio: $aspectRatio.
            Concept: $prompt
            For each shot include a detailed visual generation prompt, camera movement, and short voiceover/sound cue.
        """.trimIndent()
        val jsonText = runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(request).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Empty storyboard returned.")
        val arr = JSONObject(jsonText).getJSONArray("shots")
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            StoryboardShot(
                shotNumber = obj.optInt("shotNumber", i + 1),
                timeRange = obj.optString("timeRange", "0:0${i * 4}-0:0${(i + 1) * 4}"),
                visualPrompt = obj.optString("visualPrompt", ""),
                cameraMove = obj.optString("cameraMove", "Smooth dolly"),
                voiceover = obj.optString("voiceover", "")
            )
        }
    }

    suspend fun generateImage(
        prompt: String,
        style: String,
        aspectRatioLabel: String,
        resolutionLabel: String,
        mode: String,
        referenceBitmap: Bitmap?
    ): Bitmap {
        val ratio = when (aspectRatioLabel) {
            "16:9" -> AspectRatio.LANDSCAPE_16x9
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "4:3" -> AspectRatio.LANDSCAPE_4x3
            "3:4" -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.SQUARE_1x1
        }
        val size = when (resolutionLabel) {
            "2K" -> ImageSize.SIZE_2K
            else -> ImageSize.SIZE_1K
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(size)
                .build()
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
        val styledPrompt = when (mode) {
            "Remove Background" -> "Isolate the main subject sharply and place it on a clean pure solid white studio background with crisp edges. $prompt"
            "Enhance" -> "Upscale, sharpen micro-details, balance professional lighting and natural color grading while keeping the exact subject intact. $prompt"
            "Image-to-Image" -> "Transform this reference image in $style style: $prompt"
            else -> "$prompt. Aesthetic style: $style. High clarity, cohesive lighting, polished composition."
        }
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (referenceBitmap != null) {
                imageModel.generateContent(
                    content {
                        image(referenceBitmap)
                        text(styledPrompt)
                    }
                )
            } else {
                imageModel.generateContent(styledPrompt)
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("No image was returned by Gemini. Try rephrasing your prompt.")
        }
    }
}
