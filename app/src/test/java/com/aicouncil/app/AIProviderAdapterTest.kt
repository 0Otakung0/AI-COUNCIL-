package com.aicouncil.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AIProviderAdapterTest {
    @Test
    fun openAiCompatibleBuildsChatCompletionsRequest() {
        val adapter = OpenAICompatibleAdapter()
        val request = adapter.buildRequest(
            "test-model",
            "system rules",
            listOf(JSONObject().put("role", "assistant").put("content", "earlier answer")),
            "new question"
        )

        assertEquals("test-model", request.getString("model"))
        val messages = request.getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("assistant", messages.getJSONObject(1).getString("role"))
        assertEquals("user", messages.getJSONObject(2).getString("role"))
        assertEquals("new question", messages.getJSONObject(2).getString("content"))
    }

    @Test
    fun openAiCompatibleExtractsTextResponse() {
        val adapter = OpenAICompatibleAdapter()
        val response = """{"choices":[{"message":{"content":"Council response"}}]}"""
        assertEquals("Council response", adapter.extractText(response))
    }

    @Test
    fun openAiCompatibleExtractsTextBlocks() {
        val adapter = OpenAICompatibleAdapter()
        val response = """{"choices":[{"message":{"content":[{"type":"text","text":"Part A"},{"type":"image","data":"ignored"},{"type":"text","text":" Part B"}]}}]}"""
        assertEquals("Part A Part B", adapter.extractText(response))
    }

    @Test
    fun anthropicBuildsNativeMessagesRequestWithoutUnsupportedSamplingFields() {
        val adapter = AnthropicAdapter()
        val request = adapter.buildRequest("claude-test", "system rules", emptyList(), "question")

        assertEquals("claude-test", request.getString("model"))
        assertEquals(1024, request.getInt("max_tokens"))
        assertEquals("system rules", request.getString("system"))
        assertEquals("user", request.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertFalse(request.has("temperature"))
        assertFalse(request.has("top_p"))
        assertFalse(request.has("top_k"))
    }

    @Test
    fun anthropicExtractsOnlyTextContentBlocks() {
        val adapter = AnthropicAdapter()
        val response = """{"content":[{"type":"text","text":"Hello "},{"type":"tool_use","id":"x"},{"type":"text","text":"there"}]}"""
        assertEquals("Hello there", adapter.extractText(response))
    }

    @Test
    fun geminiBuildsGenerateContentRequest() {
        val adapter = GeminiAdapter()
        val request = adapter.buildRequest("gemini-test", "system rules", emptyList(), "question")

        assertEquals("system rules", request.getJSONObject("systemInstruction")
            .getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("user", request.getJSONArray("contents").getJSONObject(0).getString("role"))
        assertEquals("question", request.getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals(1024, request.getJSONObject("generationConfig").getInt("maxOutputTokens"))
    }

    @Test
    fun geminiResolvesNativeEndpointAndExtractsCandidateText() {
        val adapter = GeminiAdapter()
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-test:generateContent",
            adapter.resolveEndpoint("", "gemini-test")
        )
        val response = """{"candidates":[{"content":{"parts":[{"text":"Gemini "},{"text":"answer"}]}}]}"""
        assertEquals("Gemini answer", adapter.extractText(response))
    }

    @Test(expected = IllegalArgumentException::class)
    fun geminiRejectsMalformedModelIds() {
        GeminiAdapter().resolveEndpoint("", "model/name?bad=true")
    }

    @Test
    fun allAdaptersRejectEmptyTextResponses() {
        val invalidResponses = listOf(
            { OpenAICompatibleAdapter().extractText("""{"choices":[{"message":{"content":""}}]}""") },
            { AnthropicAdapter().extractText("""{"content":[]}""") },
            { GeminiAdapter().extractText("""{"candidates":[{"content":{"parts":[]}}]}""") }
        )
        invalidResponses.forEach { operation ->
            val failed = runCatching { operation() }.isFailure
            assertTrue("Expected an empty response to be rejected", failed)
        }
    }
}
