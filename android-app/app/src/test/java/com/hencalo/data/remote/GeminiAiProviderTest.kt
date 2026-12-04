package com.hencalo.data.remote

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiAiProviderTest {

    @Test
    fun `analyzeMealPhoto fails cleanly when api key is empty`() = runTest {
        val provider = GeminiAiProvider()
        val result = provider.analyzeMealPhoto(
            jpegBytes = byteArrayOf(1, 2, 3),
            prompt = "test",
            apiKey = "",
            model = "gemini-2.5-flash",
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Gemini API Key") == true)
    }

    @Test
    fun `gemini response JSON deserialization extracts candidate text`() {
        val sampleResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "{\"meal_title\":\"Phở bò tái\",\"items\":[]}" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true }
        val parsed = json.decodeFromString<GeminiResponse>(sampleResponse)
        val extracted = parsed.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
        assertEquals("{\"meal_title\":\"Phở bò tái\",\"items\":[]}", extracted)
    }
}
