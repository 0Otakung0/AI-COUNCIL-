package com.aicouncil.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection

/**
 * Converts normalized Council prompts to provider-specific HTTP requests
 * and converts provider responses back to plain Council text.
 */
internal interface AIProviderAdapter {
    fun resolveEndpoint(configuredEndpoint: String, model: String): String
    fun configureConnection(connection: HttpURLConnection, apiKey: String)
    fun buildRequest(
        model: String,
        systemPrompt: String,
        priorMessages: List<JSONObject>,
        userPrompt: String
    ): JSONObject
    fun extractText(responseBody: String): String
}

internal class OpenAICompatibleAdapter : AIProviderAdapter {
    override fun resolveEndpoint(configuredEndpoint: String, model: String): String =
        configuredEndpoint

    override fun configureConnection(connection: HttpURLConnection, apiKey: String) {
        connection.setRequestProperty("Accept", "application/json")
        apiKey.takeIf { it.isNotBlank() }?.let {
            connection.setRequestProperty("Authorization", "Bearer $it")
        }
    }

    override fun buildRequest(
        model: String,
        systemPrompt: String,
        priorMessages: List<JSONObject>,
        userPrompt: String
    ): JSONObject {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        priorMessages.forEach { messages.put(JSONObject(it.toString())) }
        messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        return JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.7)
    }

    override fun extractText(responseBody: String): String {
        val json = JSONObject(responseBody)
        val choices = json.optJSONArray("choices")
            ?: throw IllegalStateException("รูปแบบคำตอบไม่ใช่ Chat Completions: ไม่พบ choices")
        val message = choices.optJSONObject(0)?.optJSONObject("message")
            ?: throw IllegalStateException("Chat Completions ไม่ส่ง message กลับมา")
        val content = message.opt("content")
        val text = when (content) {
            is String -> content
            is JSONArray -> buildString {
                for (index in 0 until content.length()) {
                    val part = content.optJSONObject(index) ?: continue
                    if (part.optString("type") == "text") append(part.optString("text"))
                }
            }
            else -> ""
        }.trim()
        return text.ifBlank {
            throw IllegalStateException("ไม่พบข้อความที่อ่านได้ใน Chat Completions response")
        }
    }
}

internal class AnthropicAdapter : AIProviderAdapter {
    override fun resolveEndpoint(configuredEndpoint: String, model: String): String =
        "https://api.anthropic.com/v1/messages"

    override fun configureConnection(connection: HttpURLConnection, apiKey: String) {
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("x-api-key", apiKey)
        connection.setRequestProperty("anthropic-version", "2026-10-21")
    }

    override fun buildRequest(
        model: String,
        systemPrompt: String,
        priorMessages: List<JSONObject>,
        userPrompt: String
    ): JSONObject {
        val messages = JSONArray()
        priorMessages.forEach { prior ->
            val role = if (prior.optString("role") == "assistant") "assistant" else "user"
            messages.put(JSONObject().put("role", role).put("content", prior.optString("content")))
        }
        messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        return JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", systemPrompt)
            .put("messages", messages)
            .put("temperature", 0.7)
    }

    override fun extractText(responseBody: String): String {
        val content = JSONObject(responseBody).optJSONArray("content")
            ?: throw IllegalStateException("Anthropic response ไม่พบ content")
        val text = buildString {
            for (index in 0 until content.length()) {
                val block = content.optJSONObject(index) ?: continue
                if (block.optString("type") == "text") append(block.optString("text"))
            }
        }.trim()
        return text.ifBlank { throw IllegalStateException("Anthropic response ไม่มีข้อความ") }
    }
}

internal class GeminiAdapter : AIProviderAdapter {
    override fun resolveEndpoint(configuredEndpoint: String, model: String): String {
        require(model.isNotBlank() && !model.contains("/") && !model.contains(" ")) {
            "Gemini Model ID ไม่ถูกต้อง"
        }
        return "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
    }

    override fun configureConnection(connection: HttpURLConnection, apiKey: String) {
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("x-goog-api-key", apiKey)
    }

    override fun buildRequest(
        model: String,
        systemPrompt: String,
        priorMessages: List<JSONObject>,
        userPrompt: String
    ): JSONObject {
        val contents = JSONArray()
        priorMessages.forEach { prior ->
            val role = if (prior.optString("role") == "assistant") "model" else "user"
            contents.put(JSONObject()
                .put("role", role)
                .put("parts", JSONArray().put(JSONObject().put("text", prior.optString("content")))))
        }
        contents.put(JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", userPrompt))))
        return JSONObject()
            .put("systemInstruction", JSONObject()
                .put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1024))
    }

    override fun extractText(responseBody: String): String {
        val candidates = JSONObject(responseBody).optJSONArray("candidates")
            ?: throw IllegalStateException("Gemini response ไม่พบ candidates")
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("Gemini response ไม่พบข้อความ")
        val text = buildString {
            for (index in 0 until parts.length()) {
                val part = parts.optJSONObject(index) ?: continue
                append(part.optString("text"))
            }
        }.trim()
        return text.ifBlank { throw IllegalStateException("Gemini response ไม่มีข้อความ") }
    }
}
