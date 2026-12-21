package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiLogicHelpersTest {

    @Test
    fun computePixelMetrics_uniformImageReturnsCenter() {
        val w = 32
        val h = 32
        val pixels = IntArray(w * h) { 0xFF808080.toInt() }
        val metrics = CompositionAnalyzer.computePixelMetrics(pixels, w, h)
        assertEquals(0.5f, metrics.subjectX, 0.01f)
        assertEquals(0.5f, metrics.subjectY, 0.01f)
    }

    @Test
    fun computePixelMetrics_tracksStrongEdgeClusterWithoutWeakNoiseDilution() {
        val w = 40
        val h = 40
        val pixels = IntArray(w * h) { 0xFF404040.toInt() }
        // Strong bright square placed on the right side (x in 28..35, y in 16..24)
        for (y in 16..24) {
            for (x in 28..35) {
                pixels[y * w + x] = 0xFFFFFFFF.toInt()
            }
        }
        val metrics = CompositionAnalyzer.computePixelMetrics(pixels, w, h)
        assertTrue("Expected subjectX on the right (>0.65), got ${metrics.subjectX}", metrics.subjectX > 0.65f)
        assertEquals(0.5f, metrics.subjectY, 0.08f)
    }

    @Test
    fun isRedBlueVisionMatch_strictlyValidatesColors() {
        assertTrue(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("""{"left":"red","right":"blue"}"""))
        assertTrue(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("""```json
            {"left":"màu đỏ","right":"xanh dương"}
        ```"""))
        // Must reject green / generic "xanh"
        assertFalse(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("""{"left":"red","right":"green"}"""))
        assertFalse(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("""{"left":"đỏ","right":"xanh lá"}"""))
        assertFalse(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("""{"left":"đỏ","right":"xanh"}"""))
        // Must reject reversed halves and non-JSON text
        assertFalse(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("""{"left":"blue","right":"red"}"""))
        assertFalse(OpenAiCompatibleAdvisorProvider.isRedBlueVisionMatch("left is red and right is blue"))
    }

    @Test
    fun extractAssistantTextFromBody_handlesNullAndPartsArray() {
        val nullContent = """{"choices":[{"message":{"role":"assistant","content":null}}]}"""
        assertEquals("", OpenAiCompatibleAdvisorProvider.extractAssistantTextFromBody(nullContent))

        val arrayContent = """{"choices":[{"message":{"role":"assistant","content":[{"type":"text","text":"{\"left\":\"red\","},{"type":"text","text":"\"right\":\"blue\"}"}]}}]}"""
        assertEquals(
            """{"left":"red","right":"blue"}""",
            OpenAiCompatibleAdvisorProvider.extractAssistantTextFromBody(arrayContent)
        )
    }
}
