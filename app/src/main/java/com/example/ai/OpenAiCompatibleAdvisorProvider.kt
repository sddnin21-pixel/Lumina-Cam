package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import androidx.core.graphics.createBitmap
import com.example.data.model.AiConfig
import com.example.data.model.AiJsonMode
import com.example.data.model.AiModelInfo
import com.example.data.model.AiPhotoCritique
import com.example.data.model.AiSceneAdvice
import com.example.data.model.AiTestResult
import com.example.data.model.AiTestStepResult
import com.example.data.model.AiUrlValidator
import com.example.data.model.SoocPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Pure JDK/Android OpenAI-compatible BYOK client using HttpURLConnection + org.json.
 * Security guarantees:
 * - Never logs API keys or Authorization headers.
 * - Rejects non-HTTPS public URLs unless user explicitly allows cleartext HTTP.
 * - Always calls HttpURLConnection.disconnect() in finally blocks.
 */
class OpenAiCompatibleAdvisorProvider : SceneAdvisorProvider {

    suspend fun fetchModels(config: AiConfig, apiKey: String): Result<List<AiModelInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = AiUrlValidator.normalizeBaseUrl(config.baseUrl)
                validateUrlPolicy(baseUrl, config.allowPublicHttpOverride)
                val modelsPath = AiUrlValidator.normalizePath(config.modelsPath, "/models")
                val response = executeRequest(
                    urlStr = "$baseUrl$modelsPath",
                    method = "GET",
                    apiKey = apiKey,
                    body = null,
                    timeoutMs = config.timeoutSec.coerceIn(5, 60) * 1000
                )
                if (response.code !in 200..299) {
                    error("HTTP ${response.code}: ${extractErrorMessage(response.body)}")
                }
                val root = JSONObject(response.body)
                val arr = root.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<AiModelInfo>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id").trim()
                    if (id.isNotEmpty()) {
                        list.add(
                            AiModelInfo(
                                id = id,
                                isLikelyVision = AiUrlValidator.isLikelyVisionModel(id)
                            )
                        )
                    }
                }
                list.sortedWith(compareByDescending<AiModelInfo> { it.isLikelyVision }.thenBy { it.id })
            }
        }

    /**
     * Real 3-step BYOK Vision diagnostic:
     * 1. Ping /models (verifies Base URL + Auth)
     * 2. Text chat ping (verifies Model ID + token field compatibility)
     * 3. Vision test using an in-memory 64×64 PNG (left half RED, right half BLUE)
     */
    suspend fun testConnectionAndVision(
        config: AiConfig,
        apiKey: String
    ): AiTestResult = withContext(Dispatchers.IO) {
        val baseUrl = AiUrlValidator.normalizeBaseUrl(config.baseUrl)
        val modelsPath = AiUrlValidator.normalizePath(config.modelsPath, "/models")
        val chatPath = AiUrlValidator.normalizePath(config.chatPath, "/chat/completions")

        val policyErr = runCatching { validateUrlPolicy(baseUrl, config.allowPublicHttpOverride) }.exceptionOrNull()
        if (policyErr != null) {
            return@withContext AiTestResult(
                ok = false,
                latencyMs = 0L,
                supportsResponseFormat = config.supportsResponseFormat,
                useMaxCompletionTokens = config.useMaxCompletionTokens,
                steps = listOf(
                    AiTestStepResult("Bước 1 · /models", false, policyErr.message ?: "URL không hợp lệ"),
                    AiTestStepResult("Bước 2 · Chat văn bản", false, "Chưa chạy"),
                    AiTestStepResult("Bước 3 · Vision 64×64", false, "Chưa chạy")
                ),
                errorSummary = policyErr.message
            )
        }
        if (apiKey.isBlank() && !config.noKeyRequired && !AiUrlValidator.isLocalOrPrivateUrl(baseUrl)) {
            val msg = "Vui lòng nhập API Key cho endpoint đám mây."
            return@withContext AiTestResult(
                ok = false,
                latencyMs = 0L,
                supportsResponseFormat = config.supportsResponseFormat,
                useMaxCompletionTokens = config.useMaxCompletionTokens,
                steps = listOf(
                    AiTestStepResult("Bước 1 · /models", false, "Chưa nhập API Key"),
                    AiTestStepResult("Bước 2 · Chat văn bản", false, "Chưa chạy"),
                    AiTestStepResult("Bước 3 · Vision 64×64", false, "Chưa chạy")
                ),
                errorSummary = msg
            )
        }
        val model = config.modelId.trim()
        if (model.isBlank()) {
            val msg = "Vui lòng nhập hoặc chọn một Model ID."
            return@withContext AiTestResult(
                ok = false,
                latencyMs = 0L,
                supportsResponseFormat = config.supportsResponseFormat,
                useMaxCompletionTokens = config.useMaxCompletionTokens,
                steps = listOf(
                    AiTestStepResult("Bước 1 · /models", false, "Chưa chọn Model ID"),
                    AiTestStepResult("Bước 2 · Chat văn bản", false, "Chưa chạy"),
                    AiTestStepResult("Bước 3 · Vision 64×64", false, "Chưa chạy")
                ),
                errorSummary = msg
            )
        }

        val timeoutMs = config.timeoutSec.coerceIn(5, 60) * 1000

        // Step 1: /models
        val t1Start = System.currentTimeMillis()
        val s1Resp = runCatching {
            executeRequest("$baseUrl$modelsPath", "GET", apiKey, null, timeoutMs)
        }
        val t1Ms = System.currentTimeMillis() - t1Start
        val step1 = s1Resp.fold(
            onSuccess = { r ->
                if (r.code in 200..299) {
                    val count = runCatching { JSONObject(r.body).optJSONArray("data")?.length() ?: 0 }.getOrDefault(0)
                    AiTestStepResult("Bước 1 · /models", true, "Kết nối OK ($count model)", t1Ms)
                } else {
                    AiTestStepResult("Bước 1 · /models", false, "HTTP ${r.code}: ${extractErrorMessage(r.body)}", t1Ms)
                }
            },
            onFailure = { e -> AiTestStepResult("Bước 1 · /models", false, e.localizedMessage ?: "Lỗi mạng", t1Ms) }
        )

        // Step 2: Text ping
        val t2Start = System.currentTimeMillis()
        var prefersMaxCompletion = config.useMaxCompletionTokens
        val step2Result = runCatching {
            val payload = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with OK only.")))
                if (prefersMaxCompletion) put("max_completion_tokens", 16) else put("max_tokens", 16)
            }
            var resp = executeRequest("$baseUrl$chatPath", "POST", apiKey, payload.toString(), timeoutMs)
            // Retry with max_completion_tokens for newer OpenAI reasoning/GPT-5 style endpoints
            if (!prefersMaxCompletion && resp.code == 400 && resp.body.contains("max_completion_tokens", ignoreCase = true)) {
                prefersMaxCompletion = true
                payload.remove("max_tokens")
                payload.put("max_completion_tokens", 16)
                resp = executeRequest("$baseUrl$chatPath", "POST", apiKey, payload.toString(), timeoutMs)
            }
            resp
        }
        val t2Ms = System.currentTimeMillis() - t2Start
        val step2 = step2Result.fold(
            onSuccess = { r ->
                if (r.code in 200..299) {
                    val reply = extractAssistantText(r.body).take(24)
                    AiTestStepResult("Bước 2 · Chat văn bản", true, "Phản hồi: \"$reply\"", t2Ms)
                } else {
                    AiTestStepResult("Bước 2 · Chat văn bản", false, "HTTP ${r.code}: ${extractErrorMessage(r.body)}", t2Ms)
                }
            },
            onFailure = { e -> AiTestStepResult("Bước 2 · Chat văn bản", false, e.localizedMessage ?: "Lỗi kết nối model", t2Ms) }
        )

        if (!step2.passed) {
            return@withContext AiTestResult(
                ok = false,
                latencyMs = t1Ms + t2Ms,
                supportsResponseFormat = config.supportsResponseFormat,
                useMaxCompletionTokens = prefersMaxCompletion,
                steps = listOf(
                    step1,
                    step2,
                    AiTestStepResult("Bước 3 · Vision 64×64", false, "Bỏ qua vì bước 2 chưa đạt")
                ),
                errorSummary = step2.detail
            )
        }

        // Step 3: Vision check with 64×64 PNG (left RED, right BLUE)
        val t3Start = System.currentTimeMillis()
        var jsonSupported = config.supportsResponseFormat
        val testPngB64 = generateRedBlueTestPngBase64()
        val step3Result = runCatching {
            val contentArr = JSONArray()
                .put(
                    JSONObject()
                        .put("type", "text")
                        .put(
                            "text",
                            "Look at this 64x64 test image split vertically into two solid halves. " +
                                "Reply ONLY JSON: {\"left\":\"color\",\"right\":\"color\"}"
                        )
                )
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/png;base64,$testPngB64"))
                )
            val payload = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
                if (prefersMaxCompletion) put("max_completion_tokens", 120) else put("max_tokens", 120)
                if (config.jsonMode == AiJsonMode.AUTO) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
            }
            var resp = executeRequest("$baseUrl$chatPath", "POST", apiKey, payload.toString(), timeoutMs)
            if (resp.code == 400 && resp.body.contains("response_format", ignoreCase = true)) {
                jsonSupported = false
                payload.remove("response_format")
                resp = executeRequest("$baseUrl$chatPath", "POST", apiKey, payload.toString(), timeoutMs)
            }
            resp
        }
        val t3Ms = System.currentTimeMillis() - t3Start
        val step3 = step3Result.fold(
            onSuccess = { r ->
                if (r.code in 200..299) {
                    val text = extractAssistantText(r.body)
                    if (isRedBlueVisionMatch(text)) {
                        AiTestStepResult("Bước 3 · Vision 64×64", true, "Nhận diện đúng Trái Đỏ / Phải Xanh dương", t3Ms)
                    } else {
                        AiTestStepResult("Bước 3 · Vision 64×64", false, "Model không nhận đúng ảnh test: ${text.take(48)}", t3Ms)
                    }
                } else {
                    AiTestStepResult("Bước 3 · Vision 64×64", false, "HTTP ${r.code}: ${extractErrorMessage(r.body)}", t3Ms)
                }
            },
            onFailure = { e -> AiTestStepResult("Bước 3 · Vision 64×64", false, e.localizedMessage ?: "Lỗi Vision", t3Ms) }
        )

        val allOk = step1.passed && step2.passed && step3.passed
        AiTestResult(
            ok = allOk,
            latencyMs = t3Ms,
            supportsResponseFormat = jsonSupported,
            useMaxCompletionTokens = prefersMaxCompletion,
            steps = listOf(step1, step2, step3),
            errorSummary = if (!step3.passed) step3.detail else if (!step1.passed) step1.detail else null
        )
    }

    override suspend fun analyzeFrame(
        bitmap: Bitmap,
        config: AiConfig,
        apiKey: String
    ): Result<AiSceneAdvice> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = AiUrlValidator.normalizeBaseUrl(config.baseUrl)
            validateUrlPolicy(baseUrl, config.allowPublicHttpOverride)
            val jpegB64 = encodeResizedJpegBase64(bitmap, maxDim = config.imageMaxPx.coerceIn(384, 768), quality = config.jpegQuality)
            val validPresetIds = SoocPresets.ALL.map { it.id }.toSet()
            val prompt = """
                Bạn là trợ lý bố cục máy ảnh. Phân tích khung hình và trả về JSON duy nhất:
                {"scene":"tên bối cảnh ngắn","instruction":"chỉ dẫn ngắn dưới 10 từ tiếng Việt",
                 "suggestedZoom":1.0,"suggestedPreset":"natural|muted|portrait|vivid|hdr_scape|cool_muted|slide|slide_faded|slide_mist|neg_soft|neg_pastel|neg_dense",
                 "subjectX":0.5,"subjectY":0.5,"targetX":0.333,"targetY":0.333}
                subjectX, subjectY là vị trí chủ thể chính hiện tại trong khoảng [0, 1].
                targetX, targetY là điểm mạnh 1/3 đề xuất đặt chủ thể trong khoảng [0, 1].
            """.trimIndent()

            val text = callVisionChat(baseUrl, config, apiKey, prompt, jpegB64, minTokens = 600)
            val obj = parseSafeJsonObject(text)
            val rawPreset = obj.optString("suggestedPreset", "").trim().lowercase()
            val validatedPreset = if (rawPreset in validPresetIds) rawPreset else ""

            val sx = obj.optDouble("subjectX", Double.NaN)
            val sy = obj.optDouble("subjectY", Double.NaN)
            val tx = obj.optDouble("targetX", Double.NaN)
            val ty = obj.optDouble("targetY", Double.NaN)
            val subjectX = if (sx.isFinite()) sx.toFloat().coerceIn(0.05f, 0.95f) else 0.5f
            val subjectY = if (sy.isFinite()) sy.toFloat().coerceIn(0.05f, 0.95f) else 0.5f
            val targetX = if (tx.isFinite()) tx.toFloat().coerceIn(0.1f, 0.9f) else if (subjectX < 0.5f) 0.333f else 0.667f
            val targetY = if (ty.isFinite()) ty.toFloat().coerceIn(0.1f, 0.9f) else if (subjectY < 0.5f) 0.333f else 0.667f

            AiSceneAdvice(
                sceneLabel = obj.optString("scene", "Khung hình").ifBlank { "Khung hình" },
                tip = obj.optString("instruction", "Đưa chủ thể về điểm mạnh 1/3").ifBlank { "Đưa chủ thể về điểm mạnh 1/3" },
                suggestedZoom = obj.optDouble("suggestedZoom", 1.0).let { if (it.isFinite()) it.toFloat() else 1.0f }.coerceIn(0.6f, 5.0f),
                recommendedPresetId = validatedPreset,
                recommendedSoocId = validatedPreset,
                subjectX = subjectX,
                subjectY = subjectY,
                targetX = targetX,
                targetY = targetY,
                targetOffsetX = targetX - subjectX,
                targetOffsetY = targetY - subjectY,
                fromOnlineAi = true
            )
        }
    }

    override suspend fun critiquePhoto(
        bitmap: Bitmap,
        config: AiConfig,
        apiKey: String
    ): Result<AiPhotoCritique> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = AiUrlValidator.normalizeBaseUrl(config.baseUrl)
            validateUrlPolicy(baseUrl, config.allowPublicHttpOverride)
            val jpegB64 = encodeResizedJpegBase64(bitmap, maxDim = config.imageMaxPx.coerceIn(512, 1024), quality = config.jpegQuality)
            val validPresetIds = SoocPresets.ALL.map { it.id }.toSet()
            val prompt = """
                Bạn là nhiếp ảnh gia biên tập. Nhận xét bức ảnh ngắn gọn bằng tiếng Việt và trả về JSON duy nhất:
                {"score":8,"composition":"nhận xét bố cục","lighting":"nhận xét ánh sáng",
                 "colorAdvice":"gợi ý chỉnh màu","suggestedPreset":"natural|portrait|vivid|slide|neg_soft|neg_dense"}
            """.trimIndent()

            val text = callVisionChat(baseUrl, config, apiKey, prompt, jpegB64, minTokens = 600)
            val obj = parseSafeJsonObject(text)
            val rawPreset = obj.optString("suggestedPreset", "").trim().lowercase()
            val validatedPreset = if (rawPreset in validPresetIds) rawPreset else "natural"
            AiPhotoCritique(
                score = obj.optInt("score", 8).coerceIn(1, 10),
                summary = obj.optString("composition", "Bố cục cân đối."),
                strength = obj.optString("lighting", "Ánh sáng tự nhiên tốt."),
                improvement = obj.optString("colorAdvice", "Giữ tương phản vừa phải."),
                recommendedSoocId = validatedPreset
            )
        }
    }

    private fun callVisionChat(
        baseUrl: String,
        config: AiConfig,
        apiKey: String,
        prompt: String,
        jpegBase64: String,
        minTokens: Int
    ): String {
        val chatPath = AiUrlValidator.normalizePath(config.chatPath, "/chat/completions")
        val contentArr = JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt))
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject()
                            .put("url", "data:image/jpeg;base64,$jpegBase64")
                            .put("detail", config.detailLevel.value)
                    )
            )
        val tokens = maxOf(minTokens, config.maxTokens).coerceIn(600, 2048)
        var useMaxCompletion = config.useMaxCompletionTokens
        var includeResponseFormat = config.jsonMode == AiJsonMode.AUTO && config.supportsResponseFormat
        val timeoutMs = config.timeoutSec.coerceIn(5, 60) * 1000

        val payload = JSONObject().apply {
            put("model", config.modelId.trim())
            val msgs = JSONArray()
            if (config.systemPrompt.isNotBlank()) {
                msgs.put(JSONObject().put("role", "system").put("content", config.systemPrompt))
            }
            msgs.put(JSONObject().put("role", "user").put("content", contentArr))
            put("messages", msgs)
            put("temperature", config.temperature.toDouble())
            if (useMaxCompletion) put("max_completion_tokens", tokens) else put("max_tokens", tokens)
            if (includeResponseFormat) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }

        var resp = executeRequest(
            urlStr = "$baseUrl$chatPath",
            method = "POST",
            apiKey = apiKey,
            body = payload.toString(),
            timeoutMs = timeoutMs
        )
        // Retry once/twice on HTTP 400 parameter incompatibilities (max_completion_tokens / response_format)
        repeat(2) {
            if (resp.code != 400) return@repeat
            var retried = false
            if (!useMaxCompletion && resp.body.contains("max_completion_tokens", ignoreCase = true)) {
                useMaxCompletion = true
                payload.remove("max_tokens")
                payload.put("max_completion_tokens", tokens)
                retried = true
            } else if (includeResponseFormat && resp.body.contains("response_format", ignoreCase = true)) {
                includeResponseFormat = false
                payload.remove("response_format")
                retried = true
            }
            if (retried) {
                resp = executeRequest(
                    urlStr = "$baseUrl$chatPath",
                    method = "POST",
                    apiKey = apiKey,
                    body = payload.toString(),
                    timeoutMs = timeoutMs
                )
            }
        }
        if (resp.code !in 200..299) {
            error("HTTP ${resp.code}: ${extractErrorMessage(resp.body)}")
        }
        return extractAssistantText(resp.body)
    }

    private data class HttpResp(val code: Int, val body: String)

    private fun executeRequest(
        urlStr: String,
        method: String,
        apiKey: String,
        body: String?,
        timeoutMs: Int
    ): HttpResp {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
            }
            if (body != null) {
                OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            return HttpResp(code, text)
        } finally {
            conn?.disconnect()
        }
    }

    private fun validateUrlPolicy(normalizedUrl: String, allowPublicHttp: Boolean) {
        if (normalizedUrl.isBlank()) error("Base URL đang trống")
        if (normalizedUrl.startsWith("http://", ignoreCase = true) &&
            !AiUrlValidator.isLocalOrPrivateUrl(normalizedUrl) &&
            !allowPublicHttp
        ) {
            error("Chặn HTTP công khai để bảo vệ API Key. Hãy dùng HTTPS hoặc bật cho phép HTTP LAN.")
        }
        if (!normalizedUrl.startsWith("https://", ignoreCase = true) &&
            !normalizedUrl.startsWith("http://", ignoreCase = true)
        ) {
            error("Base URL phải bắt đầu bằng https:// hoặc http://")
        }
    }

    private fun extractAssistantText(rawBody: String): String = extractAssistantTextFromBody(rawBody)

    companion object {
        internal fun extractAssistantTextFromBody(rawBody: String): String {
            return runCatching {
                val root = JSONObject(rawBody)
                val choices = root.optJSONArray("choices") ?: return ""
                val first = choices.optJSONObject(0) ?: return ""
                val msg = first.optJSONObject("message") ?: return ""
                if (msg.isNull("content")) return ""
                val rawContent = msg.opt("content") ?: return ""
                when (rawContent) {
                    is String -> rawContent.trim()
                    is JSONArray -> {
                        val sb = StringBuilder()
                        for (i in 0 until rawContent.length()) {
                            val part = rawContent.opt(i)
                            when (part) {
                                is String -> sb.append(part)
                                is JSONObject -> {
                                    val type = part.optString("type", "")
                                    if (type.isBlank() || type.equals("text", ignoreCase = true)) {
                                        if (!part.isNull("text")) {
                                            sb.append(part.optString("text", ""))
                                        }
                                    }
                                }
                            }
                        }
                        sb.toString().trim()
                    }
                    else -> ""
                }
            }.getOrDefault("")
        }

        internal fun isRedBlueVisionMatch(rawText: String): Boolean {
            val obj = runCatching { parseSafeJsonObjectStatic(rawText) }.getOrNull() ?: return false
            val left = obj.optString("left", "").trim().lowercase()
            val right = obj.optString("right", "").trim().lowercase()
            if (left.isEmpty() || right.isEmpty()) return false

            val leftIsRed = (left.contains("red") || left.contains("đỏ") || left.contains("do")) &&
                !left.contains("blue") && !left.contains("green") && !left.contains("xanh")
            val rightIsGreen = right.contains("green") || right.contains("xanh lá") ||
                right.contains("xanh la") || right.contains("lục") || right.contains("luc")
            val rightIsBlue = (right.contains("blue") || right.contains("xanh dương") ||
                right.contains("xanh duong") || right.contains("xanh biển") ||
                right.contains("xanh bien") || right.contains("lam")) && !rightIsGreen && !right.contains("red")

            return leftIsRed && rightIsBlue
        }

        internal fun parseSafeJsonObjectStatic(rawText: String): JSONObject {
            val cleaned = rawText
                .replace(Regex("^```json\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^```\\s*"), "")
                .replace(Regex("\\s*```$"), "")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            val slice = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
            return JSONObject(slice)
        }
    }

    private fun extractErrorMessage(rawBody: String): String {
        if (rawBody.isBlank()) return "Không có nội dung lỗi"
        return runCatching {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: rawBody.take(120)
        }.getOrDefault(rawBody.take(120))
    }

    private fun parseSafeJsonObject(rawText: String): JSONObject = parseSafeJsonObjectStatic(rawText)

    private fun generateRedBlueTestPngBase64(): String {
        val bmp = createBitmap(64, 64)
        val canvas = Canvas(bmp)
        val paint = android.graphics.Paint()
        paint.color = Color.RED
        canvas.drawRect(0f, 0f, 32f, 64f, paint)
        paint.color = Color.BLUE
        canvas.drawRect(32f, 0f, 64f, 64f, paint)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun encodeResizedJpegBase64(src: Bitmap, maxDim: Int, quality: Int): String {
        val scale = (maxDim.toFloat() / maxOf(src.width, src.height)).coerceAtMost(1f)
        val target = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                src,
                (src.width * scale).toInt().coerceAtLeast(32),
                (src.height * scale).toInt().coerceAtLeast(32),
                true
            )
        } else src
        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), out)
        if (target !== src && !target.isRecycled) target.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
