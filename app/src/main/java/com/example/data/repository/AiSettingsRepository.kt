package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiCallMode
import com.example.data.model.AiConfig
import com.example.data.model.AiDetailLevel
import com.example.data.model.AiJsonMode
import com.example.data.security.SecureKeyStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.luminaAiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lumina_ai_settings"
)

class AiSettingsRepository(
    private val context: Context,
    private val secureKeyStorage: SecureKeyStorage
) {
    private object Keys {
        val ONLINE_ENABLED = booleanPreferencesKey("ai_online_enabled")
        val PROVIDER_NAME = stringPreferencesKey("ai_provider_name")
        val BASE_URL = stringPreferencesKey("ai_base_url")
        val CHAT_PATH = stringPreferencesKey("ai_chat_path")
        val MODELS_PATH = stringPreferencesKey("ai_models_path")
        val MODEL_ID = stringPreferencesKey("ai_model_id")
        val NO_KEY_REQUIRED = booleanPreferencesKey("ai_no_key_required")
        val ALLOW_PUBLIC_HTTP = booleanPreferencesKey("ai_allow_public_http")
        val TASK_FRAMING = booleanPreferencesKey("ai_task_framing")
        val TASK_PRESET = booleanPreferencesKey("ai_task_preset")
        val TASK_CRITIQUE = booleanPreferencesKey("ai_task_critique")
        val CALL_MODE = stringPreferencesKey("ai_call_mode")
        val IMAGE_MAX_PX = intPreferencesKey("ai_image_max_px")
        val JPEG_QUALITY = intPreferencesKey("ai_jpeg_quality")
        val DETAIL_LEVEL = stringPreferencesKey("ai_detail_level")
        val TIMEOUT_SEC = intPreferencesKey("ai_timeout_sec")
        val MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        val TEMPERATURE = floatPreferencesKey("ai_temperature")
        val JSON_MODE = stringPreferencesKey("ai_json_mode")
        val INCLUDE_META = booleanPreferencesKey("ai_include_meta")
        val SYSTEM_PROMPT = stringPreferencesKey("ai_system_prompt")
        val LAST_TESTED_OK = booleanPreferencesKey("ai_last_tested_ok")
        val LAST_LATENCY_MS = longPreferencesKey("ai_last_latency_ms")
        val LAST_ERROR = stringPreferencesKey("ai_last_error")
        val SUPPORTS_RESP_FMT = booleanPreferencesKey("ai_supports_response_format")
        val USE_MAX_COMPLETION_TOKENS = booleanPreferencesKey("ai_use_max_completion_tokens")
    }

    val configFlow: Flow<AiConfig> = context.luminaAiDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            AiConfig(
                onlineEnabled = p[Keys.ONLINE_ENABLED] ?: false,
                providerName = p[Keys.PROVIDER_NAME] ?: "OpenAI-Compatible",
                baseUrl = p[Keys.BASE_URL] ?: "https://api.openai.com/v1",
                chatPath = p[Keys.CHAT_PATH] ?: "/chat/completions",
                modelsPath = p[Keys.MODELS_PATH] ?: "/models",
                modelId = p[Keys.MODEL_ID] ?: "",
                noKeyRequired = p[Keys.NO_KEY_REQUIRED] ?: false,
                allowPublicHttpOverride = p[Keys.ALLOW_PUBLIC_HTTP] ?: false,
                enableFramingTask = p[Keys.TASK_FRAMING] ?: true,
                enablePresetTask = p[Keys.TASK_PRESET] ?: true,
                enableCritiqueTask = p[Keys.TASK_CRITIQUE] ?: true,
                callMode = runCatching { AiCallMode.valueOf(p[Keys.CALL_MODE] ?: "") }.getOrDefault(AiCallMode.MANUAL),
                imageMaxPx = (p[Keys.IMAGE_MAX_PX] ?: 768).coerceIn(384, 1024),
                jpegQuality = (p[Keys.JPEG_QUALITY] ?: 82).coerceIn(50, 95),
                detailLevel = runCatching { AiDetailLevel.valueOf(p[Keys.DETAIL_LEVEL] ?: "") }.getOrDefault(AiDetailLevel.LOW),
                timeoutSec = (p[Keys.TIMEOUT_SEC] ?: 15).coerceIn(5, 30),
                maxTokens = (p[Keys.MAX_TOKENS] ?: 512).coerceIn(128, 2048),
                temperature = (p[Keys.TEMPERATURE] ?: 0.2f).coerceIn(0f, 0.7f),
                jsonMode = runCatching { AiJsonMode.valueOf(p[Keys.JSON_MODE] ?: "") }.getOrDefault(AiJsonMode.AUTO),
                includeCameraMetadata = p[Keys.INCLUDE_META] ?: true,
                systemPrompt = p[Keys.SYSTEM_PROMPT] ?: AiConfig.DEFAULT_SYSTEM_PROMPT,
                lastTestedOk = p[Keys.LAST_TESTED_OK] ?: false,
                lastLatencyMs = p[Keys.LAST_LATENCY_MS] ?: 0L,
                lastError = p[Keys.LAST_ERROR]?.takeIf { it.isNotBlank() },
                supportsResponseFormat = p[Keys.SUPPORTS_RESP_FMT] ?: true,
                useMaxCompletionTokens = p[Keys.USE_MAX_COMPLETION_TOKENS] ?: false
            )
        }

    suspend fun saveConfig(config: AiConfig) {
        context.luminaAiDataStore.edit { p ->
            p[Keys.ONLINE_ENABLED] = config.onlineEnabled
            p[Keys.PROVIDER_NAME] = config.providerName
            p[Keys.BASE_URL] = config.baseUrl
            p[Keys.CHAT_PATH] = config.chatPath
            p[Keys.MODELS_PATH] = config.modelsPath
            p[Keys.MODEL_ID] = config.modelId
            p[Keys.NO_KEY_REQUIRED] = config.noKeyRequired
            p[Keys.ALLOW_PUBLIC_HTTP] = config.allowPublicHttpOverride
            p[Keys.TASK_FRAMING] = config.enableFramingTask
            p[Keys.TASK_PRESET] = config.enablePresetTask
            p[Keys.TASK_CRITIQUE] = config.enableCritiqueTask
            p[Keys.CALL_MODE] = config.callMode.name
            p[Keys.IMAGE_MAX_PX] = config.imageMaxPx
            p[Keys.JPEG_QUALITY] = config.jpegQuality
            p[Keys.DETAIL_LEVEL] = config.detailLevel.name
            p[Keys.TIMEOUT_SEC] = config.timeoutSec
            p[Keys.MAX_TOKENS] = config.maxTokens
            p[Keys.TEMPERATURE] = config.temperature
            p[Keys.JSON_MODE] = config.jsonMode.name
            p[Keys.INCLUDE_META] = config.includeCameraMetadata
            p[Keys.SYSTEM_PROMPT] = config.systemPrompt
            p[Keys.LAST_TESTED_OK] = config.lastTestedOk
            p[Keys.LAST_LATENCY_MS] = config.lastLatencyMs
            p[Keys.LAST_ERROR] = config.lastError.orEmpty()
            p[Keys.SUPPORTS_RESP_FMT] = config.supportsResponseFormat
            p[Keys.USE_MAX_COMPLETION_TOKENS] = config.useMaxCompletionTokens
        }
    }

    suspend fun updateEnabled(enabled: Boolean) {
        context.luminaAiDataStore.edit { p -> p[Keys.ONLINE_ENABLED] = enabled }
    }

    suspend fun updateConnectionResult(
        ok: Boolean,
        latencyMs: Long,
        supportsResponseFormat: Boolean,
        useMaxCompletionTokens: Boolean,
        errorSummary: String?
    ) {
        context.luminaAiDataStore.edit { p ->
            p[Keys.LAST_TESTED_OK] = ok
            p[Keys.LAST_LATENCY_MS] = latencyMs
            p[Keys.SUPPORTS_RESP_FMT] = supportsResponseFormat
            p[Keys.USE_MAX_COMPLETION_TOKENS] = useMaxCompletionTokens
            p[Keys.LAST_ERROR] = errorSummary.orEmpty()
        }
    }

    fun saveApiKey(rawKey: String): Boolean = secureKeyStorage.saveApiKey(rawKey)
    fun readApiKey(): String? = secureKeyStorage.readApiKey()
    fun hasApiKey(): Boolean = secureKeyStorage.hasApiKey()
    fun getMaskedApiKey(): String = secureKeyStorage.getMaskedHint()
    fun clearApiKey() = secureKeyStorage.clearApiKey()
}
