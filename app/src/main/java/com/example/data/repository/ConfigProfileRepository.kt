package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.camera.CubeLutParser
import com.example.data.model.BuiltInLuts
import com.example.data.model.GCamConfigProfile
import com.example.data.model.GCamPresets
import com.example.data.model.LutData3D
import com.example.data.model.SoocPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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

    suspend fun importSoocRecipeFromUri(uri: Uri): Result<SoocPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Không đọc được tệp công thức JSON")
                val parsed = SoocPreset.fromJsonString(raw).getOrThrow()
                saveCustomSoocRecipe(parsed).getOrThrow()
            }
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

    suspend fun importCubeLutFromUri(uri: Uri, displayName: String): Result<LutData3D> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawText = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Không đọc được tệp LUT .cube")
                val id = "custom_${System.currentTimeMillis()}"
                val parsed = CubeLutParser.parse(
                    inputStream = rawText.byteInputStream(Charsets.UTF_8),
                    id = id,
                    fallbackName = displayName.substringBeforeLast('.').ifBlank { "Custom LUT" }
                ).getOrThrow()
                File(lutsDir, "$id.cube").writeText(rawText, Charsets.UTF_8)
                parsed
            }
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
