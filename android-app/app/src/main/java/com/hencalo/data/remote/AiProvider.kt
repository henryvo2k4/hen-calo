package com.hencalo.data.remote

/**
 * Pluggable AI provider interface so HenCalo can use Gemini 2.5 Flash by default
 * and swap to OpenAI / OpenRouter / local backend in the future without touching UI.
 */
interface AiProvider {
    suspend fun analyzeMealPhoto(
        jpegBytes: ByteArray,
        prompt: String,
        apiKey: String,
        model: String,
    ): Result<String>

    suspend fun generateNutritionAdvice(
        prompt: String,
        apiKey: String,
        model: String,
    ): Result<String>

    suspend fun generateStructuredJson(
        prompt: String,
        apiKey: String,
        model: String,
    ): Result<String>
}
