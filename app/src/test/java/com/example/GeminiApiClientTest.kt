package com.example

import com.example.data.GeminiApiClient
import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiApiClientTest {

    @Test
    fun `normalizeModelId supports known models and falls back to default`() {
        assertEquals(GeminiApiClient.DEFAULT_MODEL, GeminiApiClient.normalizeModelId(null))
        assertEquals(GeminiApiClient.DEFAULT_MODEL, GeminiApiClient.normalizeModelId(""))
        assertEquals(GeminiApiClient.DEFAULT_MODEL, GeminiApiClient.normalizeModelId("unknown-model"))
        assertEquals(
            GeminiApiClient.LITE_MODEL,
            GeminiApiClient.normalizeModelId("models/${GeminiApiClient.LITE_MODEL}")
        )
        assertEquals(
            GeminiApiClient.DEFAULT_MODEL,
            GeminiApiClient.normalizeModelId("  ${GeminiApiClient.DEFAULT_MODEL}  ")
        )
    }

    @Test
    fun `resolveApiKey prefers trimmed user override and ignores placeholder`() {
        assertEquals("user-secret-key", GeminiApiClient.resolveApiKey("  user-secret-key  "))
        val expectedFallback = runCatching { BuildConfig.GEMINI_API_KEY.trim() }
            .getOrDefault("")
            .takeIf { it.isNotEmpty() && it != "MY_GEMINI_API_KEY" }
            .orEmpty()
        assertEquals(expectedFallback, GeminiApiClient.resolveApiKey("MY_GEMINI_API_KEY"))
        assertEquals(expectedFallback, GeminiApiClient.resolveApiKey("   "))
    }
}
