package com.hencalo.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

class GeminiAiProvider(
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : AiProvider {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun analyzeMealPhoto(
        jpegBytes: ByteArray,
        prompt: String,
        apiKey: String,
        model: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Chưa có Gemini API Key. Hãy vào tab Settings để nhập API Key trước khi scan nhé!")
            )
        }

        val base64Img = Base64.getEncoder().encodeToString(jpegBytes)
        val payload = GeminiRequest(
            contents = listOf(
                GeminiContent(
                    parts = listOf(
                        GeminiPart(text = prompt),
                        GeminiPart(
                            inlineData = GeminiInlineData(
                                mimeType = "image/jpeg",
                                data = base64Img,
                            )
                        ),
                    )
                )
            ),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.2,
                responseMimeType = "application/json",
            ),
        )
        executeGeminiRequest(model, apiKey, payload)
    }

    override suspend fun generateNutritionAdvice(
        prompt: String,
        apiKey: String,
        model: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Chưa có Gemini API Key. Hãy vào Settings để thiết lập.")
            )
        }
        val payload = GeminiRequest(
            contents = listOf(
                GeminiContent(parts = listOf(GeminiPart(text = prompt)))
            ),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.5,
                responseMimeType = "text/plain",
            ),
        )
        executeGeminiRequest(model, apiKey, payload)
    }

    override suspend fun generateStructuredJson(
        prompt: String,
        apiKey: String,
        model: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Chưa có Gemini API Key. Hãy vào Settings để thiết lập.")
            )
        }
        val payload = GeminiRequest(
            contents = listOf(
                GeminiContent(parts = listOf(GeminiPart(text = prompt)))
            ),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.35,
                responseMimeType = "application/json",
            ),
        )
        executeGeminiRequest(model, apiKey, payload)
    }

    private fun executeGeminiRequest(
        model: String,
        apiKey: String,
        payload: GeminiRequest,
    ): Result<String> {
        val url = "$baseUrl/$model:generateContent"
        val bodyStr = json.encodeToString(payload)
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val friendlyError = when (response.code) {
                        400, 401, 403 -> "Gemini API Key không hợp lệ hoặc chưa được cấp quyền (HTTP ${response.code}). Hãy kiểm tra lại trong Settings."
                        404 -> "Model '$model' không khả dụng (HTTP 404). Thử chọn 'gemini-3.5-flash' hoặc 'gemini-3.5-flash-lite' trong Settings."
                        429 -> "Đã vượt hạn mức request miễn phí của Gemini (HTTP 429). Vui lòng đợi 30 giây rồi thử lại."
                        else -> "Lỗi từ Gemini API (HTTP ${response.code}): ${rawBody.take(180)}"
                    }
                    return Result.failure(IOException(friendlyError))
                }

                val parsed = json.decodeFromString<GeminiResponse>(rawBody)
                val text = parsed.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.firstOrNull { !it.text.isNullOrBlank() }
                    ?.text
                    ?.trim()

                if (text.isNullOrEmpty()) {
                    Result.failure(IOException("Gemini không trả về nội dung phân tích. Vui lòng thử chụp rõ món ăn hơn."))
                } else {
                    Result.success(text)
                }
            }
        } catch (e: IOException) {
            Result.failure(IOException("Không kết nối được tới Gemini API. Kiểm tra mạng hoặc dùng tính năng tra cứu Offline nhé! (${e.message})"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

@Serializable
internal data class GeminiRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null,
)

@Serializable
internal data class GeminiContent(
    val parts: List<GeminiPart>,
)

@Serializable
internal data class GeminiPart(
    val text: String? = null,
    @SerialName("inline_data")
    val inlineData: GeminiInlineData? = null,
)

@Serializable
internal data class GeminiInlineData(
    @SerialName("mime_type")
    val mimeType: String,
    val data: String,
)

@Serializable
internal data class GeminiGenerationConfig(
    val temperature: Double = 0.2,
    val responseMimeType: String? = null,
)

@Serializable
internal data class GeminiResponse(
    val candidates: List<GeminiCandidate>? = null,
)

@Serializable
internal data class GeminiCandidate(
    val content: GeminiResponseContent? = null,
)

@Serializable
internal data class GeminiResponseContent(
    val parts: List<GeminiResponsePart>? = null,
)

@Serializable
internal data class GeminiResponsePart(
    val text: String? = null,
)
