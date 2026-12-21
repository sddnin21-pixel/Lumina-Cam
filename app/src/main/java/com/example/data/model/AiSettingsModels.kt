package com.example.data.model

import java.net.URI

enum class AiProviderTemplate(
    val label: String,
    val defaultBaseUrl: String,
    val requiresKeyDefault: Boolean,
    val defaultModel: String = ""
) {
    OPENAI("OpenAI-Compatible", "https://api.openai.com/v1", true, "gpt-4o-mini"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", true, "openai/gpt-4o-mini"),
    GEMINI_OAI("Gemini OpenAI Endpoint", "https://generativelanguage.googleapis.com/v1beta/openai", true, "gemini-2.0-flash"),
    LOCAL_LAN("Local LAN (Ollama / LM Studio)", "http://192.168.1.100:11434/v1", false, ""),
    CUSTOM("Tùy chỉnh", "", true, "")
}

enum class AiDetailLevel(val value: String, val label: String) {
    LOW("low", "Low (nhanh)"),
    AUTO("auto", "Auto"),
    HIGH("high", "High")
}

enum class AiCallMode(val label: String) {
    MANUAL("Thủ công"),
    AUTO("Tự động (≥6s)")
}

enum class AiJsonMode(val label: String) {
    AUTO("Tự động"),
    OFF("Tắt")
}

enum class AiConnectionState {
    OFFLINE,
    CONNECTED,
    SLOW,
    ERROR
}

data class AiConfig(
    val onlineEnabled: Boolean = false,
    val providerName: String = "OpenAI-Compatible",
    val baseUrl: String = "https://api.openai.com/v1",
    val chatPath: String = "/chat/completions",
    val modelsPath: String = "/models",
    val modelId: String = "",
    val noKeyRequired: Boolean = false,
    val allowPublicHttpOverride: Boolean = false,
    // Tasks
    val enableFramingTask: Boolean = true,
    val enablePresetTask: Boolean = true,
    val enableCritiqueTask: Boolean = true,
    // Behavior
    val callMode: AiCallMode = AiCallMode.MANUAL,
    val imageMaxPx: Int = 768,
    val jpegQuality: Int = 82,
    val detailLevel: AiDetailLevel = AiDetailLevel.LOW,
    val timeoutSec: Int = 15,
    val maxTokens: Int = 512,
    val temperature: Float = 0.2f,
    val jsonMode: AiJsonMode = AiJsonMode.AUTO,
    val includeCameraMetadata: Boolean = true,
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    // Learned compatibility flags from 3-step Vision Test
    val lastTestedOk: Boolean = false,
    val lastLatencyMs: Long = 0L,
    val lastError: String? = null,
    val supportsResponseFormat: Boolean = true,
    val useMaxCompletionTokens: Boolean = false
) {
    val connectionState: AiConnectionState
        get() = when {
            !onlineEnabled -> AiConnectionState.OFFLINE
            !lastError.isNullOrBlank() -> AiConnectionState.ERROR
            lastTestedOk && lastLatencyMs > 3500L -> AiConnectionState.SLOW
            lastTestedOk -> AiConnectionState.CONNECTED
            else -> AiConnectionState.OFFLINE
        }

    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "Bạn là trợ lý nhiếp ảnh ngắn gọn cho Lumina Cam. Chỉ trả lời JSON hợp lệ theo schema được yêu cầu, tiếng Việt súc tích, không bịa chi tiết không thấy trong ảnh."
    }
}

data class AiModelInfo(
    val id: String,
    val isLikelyVision: Boolean
)

data class AiTestStepResult(
    val stepTitle: String,
    val passed: Boolean,
    val detail: String,
    val latencyMs: Long = 0L
)

data class AiTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val supportsResponseFormat: Boolean,
    val useMaxCompletionTokens: Boolean,
    val steps: List<AiTestStepResult>,
    val errorSummary: String? = null
)

data class AiSceneAdvice(
    val sceneLabel: String,
    val tip: String,
    val suggestedZoom: Float,
    val recommendedPresetId: String,
    val recommendedSoocId: String,
    val subjectX: Float = 0.5f,
    val subjectY: Float = 0.5f,
    val targetX: Float = 0.333f,
    val targetY: Float = 0.333f,
    val targetOffsetX: Float = 0f,
    val targetOffsetY: Float = 0f,
    val fromOnlineAi: Boolean = false
)

data class AiPhotoCritique(
    val score: Int,
    val summary: String,
    val strength: String,
    val improvement: String,
    val recommendedSoocId: String,
    val exposureDelta: Float = 0f,
    val contrastDelta: Float = 0f,
    val highlightsDelta: Float = 0f,
    val shadowsDelta: Float = 0f
)

object AiUrlValidator {

    /**
     * Normalizes user-supplied Base URL: trims whitespace, removes trailing slashes,
     * avoids duplicate `/v1/v1`, and strips pasted `/chat/completions` or `/models`.
     */
    fun normalizeBaseUrl(raw: String): String {
        var s = raw.trim()
        if (s.isEmpty()) return ""
        s = s.substringBefore('?').substringBefore('#')
        s = s.trimEnd('/')
        if (s.endsWith("/chat/completions", ignoreCase = true)) {
            s = s.dropLast("/chat/completions".length).trimEnd('/')
        } else if (s.endsWith("/models", ignoreCase = true)) {
            s = s.dropLast("/models".length).trimEnd('/')
        }
        while (s.contains("/v1/v1")) {
            s = s.replace("/v1/v1", "/v1")
        }
        return s.trimEnd('/')
    }

    fun normalizePath(raw: String, fallback: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return fallback
        return if (t.startsWith("/")) t else "/$t"
    }

    fun isLocalOrPrivateHost(host: String): Boolean {
        val h = host.lowercase().trim()
        if (h == "localhost" || h == "127.0.0.1" || h == "::1") return true
        val parts = h.split('.')
        if (parts.size == 4) {
            val octets = parts.map { it.toIntOrNull() }
            if (octets.all { it != null && it in 0..255 }) {
                val a = octets[0]!!
                val b = octets[1]!!
                return a == 10 ||
                    (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168) ||
                    (a == 127)
            }
        }
        return h.endsWith(".local")
    }

    fun isLocalOrPrivateUrl(rawUrl: String): Boolean {
        return runCatching {
            val host = URI(normalizeBaseUrl(rawUrl)).host ?: return@runCatching false
            isLocalOrPrivateHost(host)
        }.getOrDefault(false)
    }

    sealed class UrlCheck {
        data class Valid(val normalized: String, val isPublicHttp: Boolean) : UrlCheck()
        data class Invalid(val reason: String) : UrlCheck()
    }

    fun validateBaseUrl(raw: String): UrlCheck {
        val normalized = normalizeBaseUrl(raw)
        if (normalized.isEmpty()) return UrlCheck.Invalid("Base URL đang trống")
        return runCatching {
            val uri = URI(normalized)
            val scheme = uri.scheme?.lowercase() ?: return UrlCheck.Invalid("URL cần bắt đầu bằng https:// hoặc http://")
            if (scheme != "https" && scheme != "http") {
                return UrlCheck.Invalid("Chỉ hỗ trợ giao thức http:// hoặc https://")
            }
            val host = uri.host ?: return UrlCheck.Invalid("Không xác định được tên miền / IP")
            val publicHttp = scheme == "http" && !isLocalOrPrivateHost(host)
            UrlCheck.Valid(normalized = normalized, isPublicHttp = publicHttp)
        }.getOrElse {
            UrlCheck.Invalid("Định dạng URL không hợp lệ")
        }
    }

    fun isLikelyVisionModel(modelId: String): Boolean {
        val lower = modelId.lowercase()
        val keywords = listOf("vision", "vl", "gpt-4o", "gpt-4.1", "gpt-5", "gemini", "claude", "omni", "pixtral", "llava", "qwen2-vl", "qwen2.5-vl", "gemma-3", "internvl")
        return keywords.any { lower.contains(it) }
    }
}
