package com.example.data

import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

sealed interface GeminiStreamEvent {
    data class Text(val delta: String) : GeminiStreamEvent
    data class Error(val message: String) : GeminiStreamEvent
}

object GeminiApiClient {

    const val DEFAULT_MODEL = "gemini-2.5-flash"
    const val LITE_MODEL = "gemini-2.5-flash-lite"

    val supportedModels: List<Pair<String, String>> = listOf(
        DEFAULT_MODEL to "Gemini 2.5 Flash (Balanced & Vision)",
        LITE_MODEL to "Gemini 2.5 Flash-Lite (Fastest)"
    )

    fun normalizeModelId(raw: String?): String {
        val cleaned = raw?.removePrefix("models/")?.trim().orEmpty()
        return when (cleaned) {
            DEFAULT_MODEL, LITE_MODEL -> cleaned
            else -> DEFAULT_MODEL
        }
    }

    fun resolveApiKey(userOverride: String): String {
        val trimmed = userOverride.trim()
        if (trimmed.isNotEmpty() && trimmed != "MY_GEMINI_API_KEY") return trimmed
        val builtIn = runCatching { BuildConfig.GEMINI_API_KEY.trim() }.getOrDefault("")
        return if (builtIn.isNotEmpty() && builtIn != "MY_GEMINI_API_KEY") builtIn else ""
    }

    fun chatWithGeminiStream(
        history: List<Pair<String, Boolean>>,
        contextText: String,
        apiKey: String,
        modelName: String = DEFAULT_MODEL,
        customSystemPrompt: String = "",
        attachedImageBytes: ByteArray? = null
    ): Flow<GeminiStreamEvent> = flow {
        val effectiveApiKey = resolveApiKey(apiKey)
        if (effectiveApiKey.isEmpty()) {
            emit(
                GeminiStreamEvent.Error(
                    "Gemini API key is missing. Add one in Settings → AI Tutor to use the study assistant."
                )
            )
            return@flow
        }

        // Ensure contents always starts on a user turn (drop leading greeting/model turns).
        val validHistory = history.dropWhile { (_, isUser) -> !isUser }
        if (validHistory.isEmpty()) {
            emit(GeminiStreamEvent.Error("Enter a question to start."))
            return@flow
        }

        val cleanModel = normalizeModelId(modelName)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", effectiveApiKey)
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
        }

        try {
            val baseInstruction = buildString {
                if (customSystemPrompt.isNotBlank()) {
                    append(customSystemPrompt.trim())
                } else {
                    append(
                        "You are a concise, high-yield medical tutor for NEET PG and MBBS students. " +
                            "Give structured, exam-oriented explanations using bullet points, clinical pearls, " +
                            "and clear comparisons."
                    )
                }
                if (contextText.isNotBlank()) {
                    append("\n\nActive lecture context: ")
                    append(contextText)
                }
                append(
                    "\n\nFormatting rule: Never use LaTeX or dollar-sign delimiters like \$Na^+\$. " +
                        "Always use clean Unicode superscripts/subscripts like Na⁺, K⁺, Ca²⁺, Mg²⁺, HCO₃⁻, pCO₂."
                )
            }

            val contentsArray = JSONArray()
            validHistory.forEachIndexed { index, (text, isUser) ->
                val parts = JSONArray().apply {
                    put(JSONObject().apply { put("text", text) })
                    if (isUser && index == validHistory.lastIndex && attachedImageBytes != null && attachedImageBytes.isNotEmpty()) {
                        put(JSONObject().apply {
                            put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", Base64.encodeToString(attachedImageBytes, Base64.NO_WRAP))
                            })
                        })
                    }
                }
                contentsArray.put(JSONObject().apply {
                    put("role", if (isUser) "user" else "model")
                    put("parts", parts)
                })
            }

            val requestBody = JSONObject().apply {
                put("contents", contentsArray)
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", baseInstruction) })
                    })
                })
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.5)
                })
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(requestBody.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.startsWith("data:")) {
                            val jsonStr = line.removePrefix("data:").trim()
                            if (jsonStr.isNotEmpty() && jsonStr != "[DONE]") {
                                val textParts = runCatching {
                                    val jsonResponse = JSONObject(jsonStr)
                                    val parts = jsonResponse
                                        .optJSONArray("candidates")
                                        ?.optJSONObject(0)
                                        ?.optJSONObject("content")
                                        ?.optJSONArray("parts")
                                    buildList {
                                        if (parts != null) {
                                            for (i in 0 until parts.length()) {
                                                val textPart = parts.optJSONObject(i)?.optString("text")
                                                if (!textPart.isNullOrEmpty()) add(textPart)
                                            }
                                        }
                                    }
                                }.getOrDefault(emptyList())
                                textParts.forEach { emit(GeminiStreamEvent.Text(it)) }
                            }
                        }
                    }
                }
            } else {
                val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                val message = runCatching {
                    JSONObject(errorBody.orEmpty()).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $responseCode"
                emit(GeminiStreamEvent.Error("Tutor error ($responseCode): $message"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                GeminiStreamEvent.Error(
                    "Connection error: ${e.localizedMessage ?: "Check your internet connection and try again."}"
                )
            )
        } finally {
            connection.disconnect()
        }
    }.flowOn(Dispatchers.IO)
}
