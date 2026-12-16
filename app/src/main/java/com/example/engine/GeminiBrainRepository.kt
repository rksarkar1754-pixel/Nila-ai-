package com.example.engine

import android.util.Log
import com.example.data.ActionType
import com.example.data.AssistantActionCommand
import com.example.data.AssistantConfig
import com.example.data.AssistantTurnResult
import com.example.data.VoiceLanguage
import com.example.service.AccessibilityBridge
import com.example.service.DiagnosticLogBus
import com.example.service.IncomingMessageNotification
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiBrain"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    "deadline exceeded"
)

class GeminiBrainRepository {

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    private var liveSocket: WebSocket? = null
    private var isLiveSessionReady = false

    private val actionResponseSchema = Schema.obj(
        properties = mapOf(
            "replyText" to Schema.string(
                description = "Natural spoken reply to the user in their preferred language (primarily Bengali unless English is preferred)."
            ),
            "actionType" to Schema.enumeration(
                values = ActionType.entries.map { it.name },
                description = "Device action to execute, or NONE for pure conversation."
            ),
            "target" to Schema.string(
                description = "App name, UI button text, contact/number, global action (BACK/HOME/RECENTS/NOTIFICATIONS/SCREENSHOT), media command (PLAY/PAUSE/NEXT/PREVIOUS), or torch state (ON/OFF)."
            ),
            "textInput" to Schema.string(
                description = "Text to type when actionType is TYPE_TEXT or SEND_MESSAGE_REPLY."
            ),
            "direction" to Schema.string(
                description = "Scroll direction: UP or DOWN."
            ),
            "pressSend" to Schema.boolean(
                description = "Whether to press Send/Search after typing."
            ),
            "requiresConfirmation" to Schema.boolean(
                description = "True for sensitive actions like MAKE_CALL or SEND_MESSAGE_REPLY when confirmation is required."
            ),
            "confirmationPrompt" to Schema.string(
                description = "Short confirmation question in Bengali if requiresConfirmation is true."
            )
        ),
        optionalProperties = listOf("target", "textInput", "direction", "pressSend", "requiresConfirmation", "confirmationPrompt")
    )

    private fun buildSystemPrompt(config: AssistantConfig): String {
        val languageDirective = when (config.voiceLanguage) {
            VoiceLanguage.BENGALI ->
                "Always respond naturally in clear, conversational Bengali (বাংলা). Understand Bengali, Banglish, and mixed English app/command names effortlessly."
            VoiceLanguage.AUTO ->
                "Respond in Bengali by default, or match the user's spoken language naturally if they speak full English. Understand Bengali and English mixed commands."
            VoiceLanguage.ENGLISH ->
                "Respond concisely and naturally in English while still understanding Bengali phrases or names."
        }

        val memoriesBlock = if (config.memories.isEmpty()) {
            "None specified."
        } else {
            config.memories.mapIndexed { idx, m -> "${idx + 1}. ${m.text}" }.joinToString("\n")
        }

        val screenSnapshot = AccessibilityBridge.serviceOrNull()?.readVisibleScreenSummary(16)
            ?: "Accessibility service currently not connected."

        return """
            You are ${config.assistantName}, a futuristic, reliable hands-free Android AI voice assistant.
            $languageDirective
            Voice persona style: ${config.voiceOption.displayName} (${config.voiceOption.subtitle}).

            CRITICAL USER MEMORIES & RULES (ALWAYS OBEY FIRST):
            $memoriesBlock

            CURRENT DEVICE CONTEXT:
            $screenSnapshot

            ACTION GUIDELINES:
            - Use OPEN_APP when the user asks to open an app (check User Memories first for custom app mappings!).
            - Use CLICK_NODE when the user asks to tap/click an item on screen.
            - Use TYPE_TEXT when the user asks to write/type/search something (set pressSend=true if they say search/send).
            - Use SCROLL with direction UP or DOWN.
            - Use GLOBAL_ACTION with target BACK, HOME, RECENTS, NOTIFICATIONS, or SCREENSHOT.
            - Use READ_SCREEN if the user asks what is on their screen right now.
            - Use MAKE_CALL with target contact name or number; set requiresConfirmation=${!config.autoSendReplies}.
            - Use READ_CALL_LOG if asked about recent or missed calls.
            - Use MEDIA_CONTROL with target PLAY, PAUSE, NEXT, or PREVIOUS.
            - Use TOGGLE_FLASHLIGHT with target ON, OFF, or TOGGLE.
            - Use OPEN_SETTINGS_PANEL for wifi, bluetooth, volume, or settings requests.
            - Keep replyText concise (1-2 sentences) for natural voice playback.
        """.trimIndent()
    }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = actionResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )
    }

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
            DiagnosticLogBus.log("Gemini", "Primary model timed out; switching to fallback", isError = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
            DiagnosticLogBus.log("Gemini", "Primary transient error; switching to fallback: ${e.message}", isError = true)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun connectLiveStreamIfKeyPresent(
        config: AssistantConfig,
        onLiveTextDelta: (String) -> Unit,
        onLiveAudioPcm: (ByteArray) -> Unit
    ) {
        disconnectLiveStream()
        val key = config.geminiApiKey.trim()
        if (key.isBlank()) {
            DiagnosticLogBus.log("GeminiLive", "No custom key; using Firebase AI Logic (App Check)")
            return
        }

        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key"
        val request = Request.Builder().url(url).build()

        DiagnosticLogBus.log("GeminiLive", "Connecting Gemini Live WebSocket stream...")
        liveSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                DiagnosticLogBus.log("GeminiLive", "WebSocket connected; sending setup handshake")
                val setupPayload = JSONObject().apply {
                    put("setup", JSONObject().apply {
                        put("model", "models/gemini-2.5-flash-native-audio-preview-12-2025")
                        put("generationConfig", JSONObject().apply {
                            put("responseModalities", JSONArray().put("TEXT"))
                            put("speechConfig", JSONObject().apply {
                                put("voiceConfig", JSONObject().apply {
                                    put("prebuiltVoiceConfig", JSONObject().apply {
                                        put("voiceName", config.voiceOption.id)
                                    })
                                })
                            })
                        })
                        put("systemInstruction", JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().put("text", buildSystemPrompt(config))))
                        })
                    })
                }
                webSocket.send(setupPayload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val json = JSONObject(text)
                    if (json.has("setupComplete")) {
                        isLiveSessionReady = true
                        DiagnosticLogBus.log("GeminiLive", "Gemini Live setupComplete ready")
                    }
                    val serverContent = json.optJSONObject("serverContent")
                    val modelTurn = serverContent?.optJSONObject("modelTurn")
                    val parts = modelTurn?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val part = parts.getJSONObject(i)
                            val txt = part.optString("text")
                            if (txt.isNotBlank()) onLiveTextDelta(txt)
                            val inlineData = part.optJSONObject("inlineData")
                            val b64 = inlineData?.optString("data").orEmpty()
                            if (b64.isNotBlank()) {
                                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                                onLiveAudioPcm(bytes)
                            }
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isLiveSessionReady = false
                DiagnosticLogBus.log("GeminiLive", "WebSocket closed/fallback: ${t.message}", isError = true)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isLiveSessionReady = false
                DiagnosticLogBus.log("GeminiLive", "WebSocket closed ($code): $reason")
            }
        })
    }

    fun disconnectLiveStream() {
        isLiveSessionReady = false
        liveSocket?.close(1000, "Session stopped")
        liveSocket = null
    }

    suspend fun processCommand(
        userText: String,
        history: List<Content>,
        config: AssistantConfig
    ): AssistantTurnResult {
        val customKey = config.geminiApiKey.trim()
        if (customKey.isNotBlank()) {
            val directResult = runCatching {
                callDirectGeminiRest(userText, history, config, customKey)
            }
            if (directResult.isSuccess) {
                return directResult.getOrThrow()
            }
            val err = directResult.exceptionOrNull()
            if (err is CancellationException) throw err
            DiagnosticLogBus.log(
                "GeminiKey",
                "Custom API key call failed (${err?.message}); trying Firebase AI Logic",
                isError = true
            )
        }

        val systemPrompt = buildSystemPrompt(config)
        val primary = createFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallback = createFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        DiagnosticLogBus.log("FirebaseAI", "Sending turn to gemini-4-hydrogen (ThinkingLevel.LOW)")
        val jsonText = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(userText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        DiagnosticLogBus.log("FirebaseAI", "Received structured response (${jsonText.length} chars)")
        return parseTurnResult(jsonText, sourceEngine = "Firebase AI Logic")
    }

    private suspend fun callDirectGeminiRest(
        userText: String,
        history: List<Content>,
        config: AssistantConfig,
        apiKey: String
    ): AssistantTurnResult = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val contentsArray = JSONArray()
        history.takeLast(8).forEach { item ->
            val role = item.role ?: "user"
            val msgText = item.parts.joinToString(" ") { part ->
                (part as? com.google.firebase.ai.type.TextPart)?.text.orEmpty()
            }.trim()
            if (msgText.isNotBlank()) {
                contentsArray.put(JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", msgText)))
                })
            }
        }
        contentsArray.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userText)))
        })

        val schemaJson = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("replyText", JSONObject().put("type", "STRING"))
                put("actionType", JSONObject().apply {
                    put("type", "STRING")
                    put("enum", JSONArray(ActionType.entries.map { it.name }))
                })
                put("target", JSONObject().put("type", "STRING"))
                put("textInput", JSONObject().put("type", "STRING"))
                put("direction", JSONObject().put("type", "STRING"))
                put("pressSend", JSONObject().put("type", "BOOLEAN"))
                put("requiresConfirmation", JSONObject().put("type", "BOOLEAN"))
                put("confirmationPrompt", JSONObject().put("type", "STRING"))
            })
            put("required", JSONArray().put("replyText").put("actionType"))
        }

        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", buildSystemPrompt(config))))
            })
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schemaJson)
                put("maxOutputTokens", 2048)
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${raw.take(180)}")
            }
            val root = JSONObject(raw)
            val text = root.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
            DiagnosticLogBus.log("GeminiKey", "Direct Gemini API response received (${text.length} chars)")
            parseTurnResult(text, sourceEngine = "Gemini Direct Key")
        }
    }

    suspend fun draftSmartReply(
        config: AssistantConfig,
        incoming: IncomingMessageNotification
    ): String {
        val memories = config.memories.joinToString("\n") { "- ${it.text}" }
        val prompt = """
            Draft a concise, natural, polite reply (1 sentence) to this incoming message.
            Sender: ${incoming.senderName}
            App: ${incoming.appLabel}
            IsGroupChat: ${incoming.isGroupChat}
            Message: "${incoming.messageText}"
            Preferred Language: ${config.voiceLanguage.displayName}
            User Rules:
            $memories
            Return ONLY the reply text to send, with no quotes or extra explanation.
        """.trimIndent()

        val primary = Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
        val fallback = Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )

        val reply = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
        return reply.ifBlank { "হ্যালো, আমি একটু পরে রিপ্লাই দিচ্ছি।" }
    }

    private fun parseTurnResult(jsonString: String, sourceEngine: String): AssistantTurnResult {
        val clean = jsonString.trim()
        val obj = JSONObject(clean)
        val replyText = obj.optString("replyText").ifBlank { "ঠিক আছে।" }
        val actionStr = obj.optString("actionType", "NONE")
        val actionType = ActionType.entries.firstOrNull { it.name == actionStr } ?: ActionType.NONE

        val command = AssistantActionCommand(
            actionType = actionType,
            target = obj.optString("target"),
            textInput = obj.optString("textInput"),
            direction = obj.optString("direction"),
            pressSend = obj.optBoolean("pressSend", false),
            requiresConfirmation = obj.optBoolean("requiresConfirmation", false),
            confirmationPrompt = obj.optString("confirmationPrompt")
        )
        return AssistantTurnResult(
            replyText = replyText,
            command = command,
            sourceEngine = sourceEngine
        )
    }
}
