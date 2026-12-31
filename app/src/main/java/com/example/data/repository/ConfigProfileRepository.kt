package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.camera.CubeLutParser
import com.example.data.model.BuiltInLuts
import com.example.data.model.GCamConfigProfile
import com.example.data.model.GCamPresets
import com.example.data.model.LutData3D
import com.example.data.model.SoocPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Manages built-in & custom GCam JSON config profiles, custom SOOC recipes,
 * imported .cube 3D LUT files, and temporary refocus cache cleanup.
 */
class ConfigProfileRepository(private val context: Context) {

    private val profilesDir: File
        get() = File(context.filesDir, "gcam_profiles").apply { mkdirs() }

    private val recipesDir: File
        get() = File(context.filesDir, "sooc_recipes").apply { mkdirs() }

    private val lutsDir: File
        get() = File(context.filesDir, "cinema_luts").apply { mkdirs() }

    private val refocusCacheDir: File
        get() = File(context.filesDir, "refocus_cache").apply { mkdirs() }

    suspend fun loadBuiltInProfilesFromAssets(): List<GCamConfigProfile> = withContext(Dispatchers.IO) {
        val assetFiles = runCatching {
            context.assets.list("configs").orEmpty()
                .filter { it.endsWith(".json", ignoreCase = true) }
        }.getOrDefault(emptyList())

        if (assetFiles.isEmpty()) return@withContext GCamPresets.ALL

        val loaded = assetFiles.mapNotNull { fileName ->
            runCatching {
                context.assets.open("configs/$fileName").use { stream ->
                    val raw = stream.bufferedReader(Charsets.UTF_8).readText()
                    GCamConfigProfile.fromJsonString(raw, isCustom = false).getOrNull()
                }
            }.getOrNull()
        }
        if (loaded.isEmpty()) return@withContext GCamPresets.ALL

        // Preserve GCamPresets.ALL order for consistent UX while keeping any extra asset profiles
        val byId = loaded.associateBy { it.id }
        val ordered = GCamPresets.ALL.map { fallback -> byId[fallback.id] ?: fallback }
        val extras = loaded.filter { p -> GCamPresets.ALL.none { it.id == p.id } }
        ordered + extras
    }

    suspend fun loadCustomProfiles(): List<GCamConfigProfile> = withContext(Dispatchers.IO) {
        profilesDir.listFiles { f -> f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    GCamConfigProfile.fromJsonString(file.readText(Charsets.UTF_8), isCustom = true).getOrNull()
                }.getOrNull()
            }
    }

    suspend fun saveCustomProfile(profile: GCamConfigProfile): Result<GCamConfigProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = profile.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
                val file = File(profilesDir, "$safeName.json")
                val saved = profile.copy(isCustom = true)
                file.writeText(saved.toJsonString(), Charsets.UTF_8)
                saved
            }
        }

    suspend fun importProfileFromUri(uri: Uri): Result<GCamConfigProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Không đọc được tệp cấu hình JSON")
                val parsed = GCamConfigProfile.fromJsonString(content, isCustom = true).getOrThrow()
                saveCustomProfile(parsed).getOrThrow()
            }
        }

    suspend fun exportProfileToUri(profile: GCamConfigProfile, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(profile.toJsonString().toByteArray(Charsets.UTF_8))
                } ?: error("Không ghi được tệp cấu hình JSON")
            }
        }

    suspend fun deleteCustomProfile(profileId: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
        File(profilesDir, "$safeName.json").delete()
    }

    // ---- Custom SOOC Recipes ----

    suspend fun loadCustomSoocRecipes(): List<SoocPreset> = withContext(Dispatchers.IO) {
        recipesDir.listFiles { f -> f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    SoocPreset.fromJsonString(file.readText(Charsets.UTF_8)).getOrNull()
                }.getOrNull()
            }
    }

    suspend fun saveCustomSoocRecipe(recipe: SoocPreset): Result<SoocPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = recipe.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
                val saved = recipe.copy(isCustom = true)
                File(recipesDir, "$safeName.json").writeText(saved.toJsonString(), Charsets.UTF_8)
                saved
            }
        }

    data class BatchSoocImportResult(
        val imported: List<SoocPreset>,
        val failed: List<Pair<String, String>>
    )

    suspend fun importSoocRecipeFromUri(uri: Uri): Result<SoocPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = readUtf8Bounded(uri)
                val obj = org.json.JSONObject(raw)
                if (!obj.has("params") && obj.optString("type") != "sooc_recipe") {
                    error("Không phải tệp công thức SOOC/HSL hợp lệ")
                }
                val parsed = SoocPreset.fromJsonString(raw).getOrThrow()
                saveCustomSoocRecipe(parsed).getOrThrow()
            }
        }

    suspend fun importSoocRecipesFromUris(uris: List<Uri>): BatchSoocImportResult =
        withContext(Dispatchers.IO) {
            val imported = mutableListOf<SoocPreset>()
            val failed = mutableListOf<Pair<String, String>>()
            uris.forEach { uri ->
                val displayName = resolveDisplayName(uri, "recipe.json")
                importSoocRecipeFromUri(uri).fold(
                    onSuccess = { imported.add(it) },
                    onFailure = { err ->
                        failed.add(displayName to (err.localizedMessage ?: "Lỗi định dạng JSON"))
                    }
                )
            }
            BatchSoocImportResult(imported = imported, failed = failed)
        }

    suspend fun exportSoocRecipeToUri(recipe: SoocPreset, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(recipe.toJsonString().toByteArray(Charsets.UTF_8))
                } ?: error("Không ghi được tệp công thức JSON")
            }
        }

    suspend fun deleteCustomSoocRecipe(recipeId: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = recipeId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
        File(recipesDir, "$safeName.json").delete()
    }

    // ---- 3D LUTs ----

    data class MixedBatchImportResult(
        val importedProfiles: List<GCamConfigProfile>,
        val importedLuts: List<LutData3D>,
        val failed: List<Pair<String, String>>
    )

    enum class BatchImportHint { JSON, CUBE, AUTO }

    fun resolveDisplayName(uri: Uri, fallback: String): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    private fun readUtf8Bounded(uri: Uri, maxBytes: Int = MAX_IMPORT_BYTES): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Không đọc được tệp đã chọn")
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    error("Tệp vượt quá giới hạn dung lượng (${maxBytes / (1024 * 1024)} MB)")
                }
                out.write(buf, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun saveCubeLutText(rawText: String, displayName: String): LutData3D {
        val id = "custom_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val fallbackTitle = displayName.substringBeforeLast('.')
            .replace(Regex("[\\r\\n\"]"), " ")
            .trim()
            .ifBlank { "Custom LUT" }
        val parsed = CubeLutParser.parse(
            inputStream = rawText.byteInputStream(Charsets.UTF_8),
            id = id,
            fallbackName = fallbackTitle
        ).getOrThrow()
        val hasTitleHeader = rawText.lineSequence().any {
            it.trimStart().startsWith("TITLE", ignoreCase = true)
        }
        val textToSave = if (hasTitleHeader) {
            rawText
        } else {
            "TITLE \"$fallbackTitle\"\n$rawText"
        }
        File(lutsDir, "$id.cube").writeText(textToSave, Charsets.UTF_8)
        return parsed
    }

    suspend fun importCubeLutFromUri(uri: Uri, displayName: String): Result<LutData3D> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawText = readUtf8Bounded(uri)
                val resolvedName = displayName.takeIf { it.isNotBlank() }
                    ?: resolveDisplayName(uri, "custom_lut.cube")
                saveCubeLutText(rawText, resolvedName)
            }
        }

    suspend fun importProfilesAndLutsFromUris(
        uris: List<Uri>,
        hint: BatchImportHint = BatchImportHint.AUTO
    ): MixedBatchImportResult = withContext(Dispatchers.IO) {
        val profiles = mutableListOf<GCamConfigProfile>()
        val luts = mutableListOf<LutData3D>()
        val failed = mutableListOf<Pair<String, String>>()

        uris.forEach { uri ->
            val fallbackName = when (hint) {
                BatchImportHint.JSON -> "config.json"
                BatchImportHint.CUBE -> "custom_lut.cube"
                BatchImportHint.AUTO -> "file"
            }
            val displayName = resolveDisplayName(uri, fallbackName)
            val result = runCatching {
                val rawText = readUtf8Bounded(uri)
                val lowerName = displayName.lowercase()
                val trimmed = rawText.trimStart()
                val isCube = when {
                    lowerName.endsWith(".cube") -> true
                    lowerName.endsWith(".json") -> false
                    hint == BatchImportHint.CUBE -> !trimmed.startsWith("{")
                    hint == BatchImportHint.JSON ->
                        trimmed.contains("LUT_3D_SIZE", ignoreCase = true) ||
                            trimmed.contains("LUT_1D_SIZE", ignoreCase = true)
                    else ->
                        !trimmed.startsWith("{") && (
                            trimmed.contains("LUT_3D_SIZE", ignoreCase = true) ||
                                trimmed.contains("LUT_1D_SIZE", ignoreCase = true)
                            )
                }

                if (isCube) {
                    luts.add(saveCubeLutText(rawText, displayName))
                } else {
                    val parsed = GCamConfigProfile.fromJsonString(rawText, isCustom = true).getOrThrow()
                    val saved = saveCustomProfile(parsed).getOrThrow()
                    profiles.add(saved)
                }
            }
            result.onFailure { err ->
                failed.add(displayName to (err.localizedMessage ?: "Lỗi định dạng tệp"))
            }
        }

        MixedBatchImportResult(
            importedProfiles = profiles,
            importedLuts = luts,
            failed = failed
        )
    }

    private companion object {
        const val MAX_IMPORT_BYTES = 20 * 1024 * 1024
    }

    suspend fun loadCustomLutList(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        lutsDir.listFiles { f -> f.extension.equals("cube", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val id = file.nameWithoutExtension
                val title = runCatching {
                    file.useLines { lines ->
                        lines.firstOrNull { it.startsWith("TITLE", ignoreCase = true) }
                            ?.substringAfter(' ')?.trim()?.trim('"')
                    }
                }.getOrNull().orEmpty().ifBlank { id }
                id to title
            }
    }

    suspend fun resolveLutData(lutId: String): LutData3D? = withContext(Dispatchers.IO) {
        if (lutId == BuiltInLuts.ID_NONE) return@withContext null
        BuiltInLuts.loadFromAssetOrFallback(context, lutId)?.let { return@withContext it }
        val file = File(lutsDir, "$lutId.cube")
        if (!file.exists()) return@withContext null
        runCatching {
            file.inputStream().use { stream ->
                CubeLutParser.parse(stream, lutId, lutId).getOrNull()
            }
        }.getOrNull()
    }

    // ---- Video Rig Presets (Tier 2 #9) ----

    private val rigPresetsDir: File
        get() = File(context.filesDir, "video_rig_presets").apply { mkdirs() }

    suspend fun loadCustomRigPresets(): List<com.example.data.model.VideoRigPreset> = withContext(Dispatchers.IO) {
        rigPresetsDir.listFiles { f -> f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    com.example.data.model.VideoRigPreset.fromJsonString(file.readText(Charsets.UTF_8)).getOrNull()
                }.getOrNull()
            }
    }

    suspend fun saveCustomRigPreset(preset: com.example.data.model.VideoRigPreset): Result<com.example.data.model.VideoRigPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = preset.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
                val saved = preset.copy(isCustom = true)
                File(rigPresetsDir, "$safeName.json").writeText(saved.toJsonString(), Charsets.UTF_8)
                saved
            }
        }

    suspend fun importRigPresetFromUri(uri: Uri): Result<com.example.data.model.VideoRigPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Không đọc được tệp rig preset JSON")
                val parsed = com.example.data.model.VideoRigPreset.fromJsonString(raw, isCustom = true).getOrThrow()
                saveCustomRigPreset(parsed).getOrThrow()
            }
        }

    suspend fun exportRigPresetToUri(preset: com.example.data.model.VideoRigPreset, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(preset.toJsonString().toByteArray(Charsets.UTF_8))
                } ?: error("Không ghi được tệp rig preset JSON")
            }
        }

    // ---- Full Settings Backup & Restore (Tier 4 #16, NEVER includes API keys) ----

    data class BackupBundle(
        val settings: com.example.data.model.CameraSettings,
        val customProfilesCount: Int,
        val customRecipesCount: Int,
        val customRigsCount: Int
    )

    suspend fun exportBackupToUri(
        settings: com.example.data.model.CameraSettings,
        uri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val profilesArr = org.json.JSONArray()
            loadCustomProfiles().forEach { profilesArr.put(org.json.JSONObject(it.toJsonString())) }
            val recipesArr = org.json.JSONArray()
            loadCustomSoocRecipes().forEach { recipesArr.put(org.json.JSONObject(it.toJsonString())) }
            val rigsArr = org.json.JSONArray()
            loadCustomRigPresets().forEach { rigsArr.put(org.json.JSONObject(it.toJsonString())) }

            val settingsObj = org.json.JSONObject().apply {
                put("aspectRatio", settings.aspectRatio.name)
                put("videoAspectRatio", settings.videoAspectRatio.name)
                put("gridMode", settings.gridMode.name)
                put("showHorizonLevel", settings.showHorizonLevel)
                put("enableWatermark", settings.enableWatermark)
                put("watermarkStyle", settings.watermarkStyle.name)
                put("watermarkFrameMode", settings.watermarkFrameMode.name)
                put("customDeviceLabel", settings.customDeviceLabel)
                put("showHistogram", settings.showHistogram)
                put("showVuMeter", settings.showVuMeter)
                put("shutterSound", settings.shutterSound)
                put("hapticEnabled", settings.hapticEnabled)
                put("mirrorSelfie", settings.mirrorSelfie)
                put("videoQuality", settings.videoQuality.name)
                put("videoFps", settings.videoFps.name)
                put("videoCodec", settings.videoCodec.name)
                put("rearPhotoResolution", settings.rearPhotoResolution.name)
                put("frontPhotoResolution", settings.frontPhotoResolution.name)
                put("videoDynamicRange", settings.videoDynamicRange.name)
                put("videoBitrate", settings.videoBitrate.name)
                put("recordLutToVideo", settings.recordLutToVideo)
                put("falseColorEnabled", settings.falseColorEnabled)
                put("waveformEnabled", settings.waveformEnabled)
                put("shutterAngleDeg", settings.shutterAngleDeg)
                put("micGainDb", settings.micGainDb.toDouble())
                put("windReductionEnabled", settings.windReductionEnabled)
                put("slateNamingTemplate", settings.slateNamingTemplate)
                put("enableRaw", settings.enableRaw)
                put("enableMirrorless", settings.enableMirrorless)
                put("enableHiRes", settings.enableHiRes)
                put("hdrMode", settings.hdrMode.name)
                put("activeProfileId", settings.activeProfileId)
                put("activeLutId", settings.activeLutId)
                put("lutIntensity", settings.lutIntensity.toDouble())
                put("peakingEnabled", settings.peakingEnabled)
                put("peakingColor", settings.peakingColor.name)
                put("peakingSensitivity", settings.peakingSensitivity.toDouble())
                put("zebraEnabled", settings.zebraEnabled)
                put("zebraThreshold", settings.zebraThreshold.toDouble())
                put("frameGuide", settings.frameGuide.name)
                put("frameGuideOpacity", settings.frameGuideOpacity.toDouble())
                put("anamorphicFactor", settings.anamorphicFactor.name)
                put("shutterDisplayMode", settings.shutterDisplayMode.name)
                put("enableLivePhoto", settings.enableLivePhoto)
                put("enableQrScan", settings.enableQrScan)
                put("enableQrAutoZoom", settings.enableQrAutoZoom)
                put("enableAstroMode", settings.enableAstroMode)
                put("activeSoocId", settings.activeSoocId)
                put("soocIntensity", settings.soocIntensity.toDouble())
                put("simulatedAperture", settings.simulatedAperture.toDouble())
                put("bokehShape", settings.bokehShape.name)
            }

            val root = org.json.JSONObject().apply {
                put("app", "LuminaCam")
                put("backupVersion", 1)
                put("timestampMs", System.currentTimeMillis())
                put("settings", settingsObj)
                put("customProfiles", profilesArr)
                put("customSoocRecipes", recipesArr)
                put("customRigPresets", rigsArr)
            }
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Không ghi được tệp sao lưu")
        }
    }

    suspend fun importBackupFromUri(uri: Uri): Result<BackupBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Không đọc được tệp sao lưu")
            val root = org.json.JSONObject(raw)
            val s = root.optJSONObject("settings") ?: error("Tệp sao lưu thiếu mục settings")

            val restoredSettings = com.example.data.model.CameraSettings(
                aspectRatio = enumOrDefault(s.optString("aspectRatio"), com.example.data.model.AspectRatioOption.RATIO_4_3),
                videoAspectRatio = enumOrDefault(s.optString("videoAspectRatio"), com.example.data.model.AspectRatioOption.RATIO_16_9),
                gridMode = enumOrDefault(s.optString("gridMode"), com.example.data.model.GridMode.THIRDS),
                showHorizonLevel = s.optBoolean("showHorizonLevel", true),
                enableWatermark = s.optBoolean("enableWatermark", false),
                watermarkStyle = enumOrDefault(s.optString("watermarkStyle"), com.example.data.model.WatermarkStyle.WHITE),
                watermarkFrameMode = enumOrDefault(s.optString("watermarkFrameMode"), com.example.data.model.WatermarkFrameMode.OFF),
                customDeviceLabel = s.optString("customDeviceLabel", "").take(36),
                showHistogram = s.optBoolean("showHistogram", true),
                showVuMeter = s.optBoolean("showVuMeter", true),
                shutterSound = s.optBoolean("shutterSound", true),
                hapticEnabled = s.optBoolean("hapticEnabled", true),
                mirrorSelfie = s.optBoolean("mirrorSelfie", true),
                videoQuality = enumOrDefault(s.optString("videoQuality"), com.example.data.model.VideoQualityOption.FHD_1080P),
                videoFps = enumOrDefault(s.optString("videoFps"), com.example.data.model.VideoFpsOption.FPS_30),
                videoCodec = enumOrDefault(s.optString("videoCodec"), com.example.data.model.VideoCodecOption.H264),
                rearPhotoResolution = enumOrDefault(s.optString("rearPhotoResolution"), com.example.data.model.RearPhotoResolutionOption.AUTO),
                frontPhotoResolution = enumOrDefault(s.optString("frontPhotoResolution"), com.example.data.model.FrontPhotoResolutionOption.AUTO),
                videoDynamicRange = enumOrDefault(s.optString("videoDynamicRange"), com.example.data.model.VideoDynamicRangeOption.SDR_8BIT),
                videoBitrate = enumOrDefault(s.optString("videoBitrate"), com.example.data.model.VideoBitrateOption.AUTO),
                recordLutToVideo = s.optBoolean("recordLutToVideo", false),
                falseColorEnabled = s.optBoolean("falseColorEnabled", false),
                waveformEnabled = s.optBoolean("waveformEnabled", false),
                shutterAngleDeg = s.optInt("shutterAngleDeg", 180).coerceIn(45, 360),
                micGainDb = s.optDouble("micGainDb", 0.0).toFloat().coerceIn(-12f, 12f),
                windReductionEnabled = s.optBoolean("windReductionEnabled", false),
                slateNamingTemplate = s.optString("slateNamingTemplate", com.example.data.model.SlateMetadata.DEFAULT_TEMPLATE).take(64),
                enableRaw = s.optBoolean("enableRaw", false),
                enableMirrorless = s.optBoolean("enableMirrorless", false),
                enableHiRes = s.optBoolean("enableHiRes", false),
                hdrMode = enumOrDefault(s.optString("hdrMode"), com.example.data.model.HdrMode.HDR_PLUS),
                activeProfileId = s.optString("activeProfileId", "leica_vibrant"),
                activeLutId = s.optString("activeLutId", BuiltInLuts.ID_NONE),
                lutIntensity = s.optDouble("lutIntensity", 1.0).toFloat().coerceIn(0f, 1f),
                peakingEnabled = s.optBoolean("peakingEnabled", false),
                peakingColor = enumOrDefault(s.optString("peakingColor"), com.example.data.model.PeakingColor.GREEN),
                peakingSensitivity = s.optDouble("peakingSensitivity", 0.55).toFloat().coerceIn(0f, 1f),
                zebraEnabled = s.optBoolean("zebraEnabled", false),
                zebraThreshold = s.optDouble("zebraThreshold", 0.90).toFloat().coerceIn(0.70f, 1f),
                frameGuide = enumOrDefault(s.optString("frameGuide"), com.example.data.model.FrameGuideOption.OFF),
                frameGuideOpacity = s.optDouble("frameGuideOpacity", 0.55).toFloat().coerceIn(0f, 0.95f),
                anamorphicFactor = enumOrDefault(s.optString("anamorphicFactor"), com.example.data.model.AnamorphicFactor.X1_0),
                shutterDisplayMode = enumOrDefault(s.optString("shutterDisplayMode"), com.example.data.model.ShutterDisplayMode.ANGLE),
                enableLivePhoto = s.optBoolean("enableLivePhoto", false),
                enableQrScan = s.optBoolean("enableQrScan", true),
                enableQrAutoZoom = s.optBoolean("enableQrAutoZoom", true),
                enableAstroMode = s.optBoolean("enableAstroMode", false),
                activeSoocId = s.optString("activeSoocId", "natural"),
                soocIntensity = s.optDouble("soocIntensity", 1.0).toFloat().coerceIn(0f, 1f),
                simulatedAperture = s.optDouble("simulatedAperture", 2.8).toFloat().coerceIn(1.4f, 16f),
                bokehShape = enumOrDefault(s.optString("bokehShape"), com.example.data.model.BokehShape.CIRCULAR)
            )

            var pCount = 0
            root.optJSONArray("customProfiles")?.let { arr ->
                for (i in 0 until arr.length()) {
                    GCamConfigProfile.fromJsonString(arr.getJSONObject(i).toString(), isCustom = true).getOrNull()?.let {
                        saveCustomProfile(it)
                        pCount++
                    }
                }
            }
            var rCount = 0
            root.optJSONArray("customSoocRecipes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    SoocPreset.fromJsonString(arr.getJSONObject(i).toString()).getOrNull()?.let {
                        saveCustomSoocRecipe(it)
                        rCount++
                    }
                }
            }
            var rigCount = 0
            root.optJSONArray("customRigPresets")?.let { arr ->
                for (i in 0 until arr.length()) {
                    com.example.data.model.VideoRigPreset.fromJsonString(arr.getJSONObject(i).toString(), isCustom = true).getOrNull()?.let {
                        saveCustomRigPreset(it)
                        rigCount++
                    }
                }
            }

            BackupBundle(restoredSettings, pCount, rCount, rigCount)
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)

    // ---- Cache management ----

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        dirSize(refocusCacheDir) + dirSize(context.cacheDir)
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        refocusCacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        context.cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        getCacheSizeBytes()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }
}
