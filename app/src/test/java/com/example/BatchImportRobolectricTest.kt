package com.example

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.ConfigProfileRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BatchImportRobolectricTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeTempFile(name: String, content: String): Uri {
        val file = File(tempFolder.root, name)
        file.writeText(content, Charsets.UTF_8)
        return Uri.fromFile(file)
    }

    private fun sampleCube2x2(title: String? = null): String = buildString {
        if (title != null) appendLine("TITLE \"$title\"")
        appendLine("LUT_3D_SIZE 2")
        appendLine("0 0 0")
        appendLine("1 0 0")
        appendLine("0 1 0")
        appendLine("1 1 0")
        appendLine("0 0 1")
        appendLine("1 0 1")
        appendLine("0 1 1")
        appendLine("1 1 1")
    }

    @Test
    fun `import multiple json profiles without explicit id keeps all distinct`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ConfigProfileRepository(app)

        val uri1 = writeTempFile("look_a.json", """{"name":"Look A","warmTint":0.1}""")
        val uri2 = writeTempFile("look_b.json", """{"name":"Look B","warmTint":-0.2}""")

        val result = repo.importProfilesAndLutsFromUris(
            listOf(uri1, uri2),
            ConfigProfileRepository.BatchImportHint.JSON
        )

        assertEquals(2, result.importedProfiles.size)
        assertEquals(0, result.importedLuts.size)
        assertTrue(result.failed.isEmpty())
        assertEquals(2, result.importedProfiles.map { it.id }.toSet().size)
        val savedIds = repo.loadCustomProfiles().map { it.id }.toSet()
        assertTrue(result.importedProfiles.all { it.id in savedIds })
    }

    @Test
    fun `import multiple cube luts preserves titles and avoids collisions`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ConfigProfileRepository(app)

        val uri1 = writeTempFile("Warm_Cinema.cube", sampleCube2x2(title = null))
        val uri2 = writeTempFile("cool_night.cube", sampleCube2x2(title = "Cool Night Pro"))

        val result = repo.importProfilesAndLutsFromUris(
            listOf(uri1, uri2),
            ConfigProfileRepository.BatchImportHint.CUBE
        )

        assertEquals(0, result.importedProfiles.size)
        assertEquals(2, result.importedLuts.size)
        assertTrue(result.failed.isEmpty())
        assertEquals(2, result.importedLuts.map { it.id }.toSet().size)

        val savedMap = repo.loadCustomLutList().toMap()
        assertEquals("Warm_Cinema", savedMap[result.importedLuts[0].id])
        assertEquals("Cool Night Pro", savedMap[result.importedLuts[1].id])
    }

    @Test
    fun `mixed batch imports valid json and cube while reporting invalid file`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ConfigProfileRepository(app)

        val jsonUri = writeTempFile("street.json", """{"id":"street_mix_1","name":"Street Mix"}""")
        val cubeUri = writeTempFile("kodak_mix.cube", sampleCube2x2(title = "Kodak Mix"))
        val badUri = writeTempFile("broken.cube", "not a valid lut file")

        val result = repo.importProfilesAndLutsFromUris(
            listOf(jsonUri, cubeUri, badUri),
            ConfigProfileRepository.BatchImportHint.AUTO
        )

        assertEquals(1, result.importedProfiles.size)
        assertEquals(1, result.importedLuts.size)
        assertEquals(1, result.failed.size)
        assertEquals("broken.cube", result.failed.first().first)
    }

    @Test
    fun `import multiple sooc hsl recipes keeps all distinct and rejects unrelated json`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ConfigProfileRepository(app)

        val r1 = writeTempFile(
            "fuji_warm.json",
            """{"type":"sooc_recipe","name":"Fuji Warm","params":{"temperature":0.25,"hsl":[{"hue":0.1,"sat":0.2,"lum":0.0}]}}"""
        )
        val r2 = writeTempFile(
            "kodak_cool.json",
            """{"name":"Kodak Cool","params":{"contrast":0.15,"shadows":-0.1}}"""
        )
        val unrelated = writeTempFile(
            "gcam_only.json",
            """{"name":"Not SOOC","warmTint":0.3}"""
        )

        val result = repo.importSoocRecipesFromUris(listOf(r1, r2, unrelated))

        assertEquals(2, result.imported.size)
        assertEquals(2, result.imported.map { it.id }.toSet().size)
        assertEquals(1, result.failed.size)
        assertEquals("gcam_only.json", result.failed.first().first)
    }
}
