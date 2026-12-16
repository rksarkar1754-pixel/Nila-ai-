package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.nilaDataStore: DataStore<Preferences> by preferencesDataStore(name = "nila_assistant_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val VOICE_OPTION = stringPreferencesKey("voice_option")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val NOISE_CANCELLATION = stringPreferencesKey("noise_cancellation")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val MEMORIES_JSON = stringPreferencesKey("memories_json")
        val SMART_AUTO_REPLY = booleanPreferencesKey("smart_auto_reply")
        val GROUP_CHAT_REPLY = booleanPreferencesKey("group_chat_reply")
        val AUTO_SEND_REPLIES = booleanPreferencesKey("auto_send_replies")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val FLOATING_BUBBLE_ENABLED = booleanPreferencesKey("floating_bubble_enabled")
        val SHOW_RAW_LOG = booleanPreferencesKey("show_raw_log")
        val OPTIONAL_DOC_URI = stringPreferencesKey("optional_doc_uri")
    }

    val configFlow: Flow<AssistantConfig> = context.nilaDataStore.data.map { prefs ->
        val defaultConfig = AssistantConfig()
        val memories = prefs[Keys.MEMORIES_JSON]?.let { parseMemories(it) } ?: defaultConfig.memories
        AssistantConfig(
            assistantName = prefs[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() } ?: defaultConfig.assistantName,
            voiceOption = VoiceOption.fromId(prefs[Keys.VOICE_OPTION] ?: defaultConfig.voiceOption.id),
            voiceLanguage = VoiceLanguage.fromId(prefs[Keys.VOICE_LANGUAGE] ?: defaultConfig.voiceLanguage.id),
            noiseCancellation = NoiseCancellationMode.fromId(
                prefs[Keys.NOISE_CANCELLATION] ?: defaultConfig.noiseCancellation.id
            ),
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty(),
            memories = memories,
            smartAutoReplyEnabled = prefs[Keys.SMART_AUTO_REPLY] ?: defaultConfig.smartAutoReplyEnabled,
            groupChatReplyEnabled = prefs[Keys.GROUP_CHAT_REPLY] ?: defaultConfig.groupChatReplyEnabled,
            autoSendReplies = prefs[Keys.AUTO_SEND_REPLIES] ?: defaultConfig.autoSendReplies,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: defaultConfig.wakeWordEnabled,
            autoStartOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: defaultConfig.autoStartOnBoot,
            floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE_ENABLED] ?: defaultConfig.floatingBubbleEnabled,
            showRawConnectionLog = prefs[Keys.SHOW_RAW_LOG] ?: defaultConfig.showRawConnectionLog
        )
    }

    val optionalDocumentUriFlow: Flow<String?> = context.nilaDataStore.data.map { prefs ->
        prefs[Keys.OPTIONAL_DOC_URI]
    }

    suspend fun getConfig(): AssistantConfig = configFlow.first()

    suspend fun saveConfig(config: AssistantConfig) {
        context.nilaDataStore.edit { prefs ->
            prefs[Keys.ASSISTANT_NAME] = config.assistantName.trim().ifBlank { "Nila" }
            prefs[Keys.VOICE_OPTION] = config.voiceOption.id
            prefs[Keys.VOICE_LANGUAGE] = config.voiceLanguage.id
            prefs[Keys.NOISE_CANCELLATION] = config.noiseCancellation.id
            prefs[Keys.GEMINI_API_KEY] = config.geminiApiKey.trim()
            prefs[Keys.MEMORIES_JSON] = serializeMemories(config.memories)
            prefs[Keys.SMART_AUTO_REPLY] = config.smartAutoReplyEnabled
            prefs[Keys.GROUP_CHAT_REPLY] = config.groupChatReplyEnabled
            prefs[Keys.AUTO_SEND_REPLIES] = config.autoSendReplies
            prefs[Keys.WAKE_WORD_ENABLED] = config.wakeWordEnabled
            prefs[Keys.AUTO_START_ON_BOOT] = config.autoStartOnBoot
            prefs[Keys.FLOATING_BUBBLE_ENABLED] = config.floatingBubbleEnabled
            prefs[Keys.SHOW_RAW_LOG] = config.showRawConnectionLog
        }
    }

    suspend fun saveOptionalDocumentUri(uri: String?) {
        context.nilaDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.OPTIONAL_DOC_URI)
            } else {
                prefs[Keys.OPTIONAL_DOC_URI] = uri
            }
        }
    }

    private fun serializeMemories(memories: List<MemoryRule>): String {
        val arr = JSONArray()
        memories.forEach { rule ->
            arr.put(JSONObject().apply {
                put("id", rule.id)
                put("text", rule.text)
            })
        }
        return arr.toString()
    }

    private fun parseMemories(raw: String): List<MemoryRule> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val text = obj.optString("text")
                    if (text.isNotBlank()) {
                        add(MemoryRule(id = obj.optString("id").ifBlank { i.toString() }, text = text))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
