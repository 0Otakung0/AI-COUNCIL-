package com.aicouncil.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Provider boundary for AI Council members.
 *
 * Implementations translate the Council's normalized prompt into a provider's
 * request format and translate the provider response back into plain text.
 */
internal interface AIProviderAdapter {
    fun buildRequest(
        model: String,
        systemPrompt: String,
        priorMessages: List<JSONObject>,
        userPrompt: String
    ): JSONObject

    fun extractText(responseBody: String): String
}

/**
 * Adapter for endpoints implementing the OpenAI Chat Completions wire format.
 * This remains the MVP default until native provider adapters are added.
 */
internal class OpenAICompatibleAdapter : AIProviderAdapter {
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
                    if (part.optString("type") == "text") {
                        append(part.optString("text"))
                    }
                }
            }
            else -> ""
        }.trim()

        return text.ifBlank {
            throw IllegalStateException("เซิร์ฟเวอร์ตอบกลับ แต่ไม่พบข้อความที่อ่านได้ใน message.content")
        }
    }
}
