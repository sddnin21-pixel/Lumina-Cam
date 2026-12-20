package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.camera.CubeLutParser
import com.example.data.model.BuiltInLuts
import com.example.data.model.GCamConfigProfile
import com.example.data.model.LutData3D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages custom GCam JSON config profiles and imported .cube 3D LUT files
 * safely inside app internal storage with Storage Access Framework import/export.
 */
class ConfigProfileRepository(private val context: Context) {

    private val profilesDir: File
        get() = File(context.filesDir, "gcam_profiles").apply { mkdirs() }

    private val lutsDir: File
        get() = File(context.filesDir, "cinema_luts").apply { mkdirs() }

    suspend fun loadCustomProfiles(): List<GCamConfigProfile> = withContext(Dispatchers.IO) {
        profilesDir.listFiles { f -> f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    GCamConfigProfile.fromJsonString(file.readText()).getOrNull()
                }.getOrNull()
            }
    }

    suspend fun saveCustomProfile(profile: GCamConfigProfile): Result<GCamConfigProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = profile.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val file = File(profilesDir, "$safeName.json")
                file.writeText(profile.toJsonString())
                profile.copy(isCustom = true)
            }
        }

    suspend fun importProfileFromUri(uri: Uri): Result<GCamConfigProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader().readText()
                } ?: error("Không đọc được tệp cấu hình JSON")
                val parsed = GCamConfigProfile.fromJsonString(content).getOrThrow()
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
        val safeName = profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        File(profilesDir, "$safeName.json").delete()
    }

    suspend fun importCubeLutFromUri(uri: Uri, displayName: String): Result<LutData3D> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawText = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader().readText()
                } ?: error("Không đọc được tệp LUT .cube")
                val id = "custom_${System.currentTimeMillis()}"
                val parsed = CubeLutParser.parse(
                    inputStream = rawText.byteInputStream(Charsets.UTF_8),
                    id = id,
                    fallbackName = displayName.substringBeforeLast('.').ifBlank { "Custom LUT" }
                ).getOrThrow()
                File(lutsDir, "$id.cube").writeText(rawText)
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
        BuiltInLuts.generateLut3D(lutId)?.let { return@withContext it }
        val file = File(lutsDir, "$lutId.cube")
        if (!file.exists()) return@withContext null
        runCatching {
            file.inputStream().use { stream ->
                CubeLutParser.parse(stream, lutId, lutId).getOrNull()
            }
        }.getOrNull()
    }
}
