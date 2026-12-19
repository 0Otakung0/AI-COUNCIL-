package com.aicouncil.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class PluginManagerActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("council_plugins", MODE_PRIVATE) }
    private lateinit var nameInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var status: TextView
    private lateinit var toolsBox: LinearLayout
    private var rpcId = 0
    private var sessionId: String? = null
    private var serverUrl = ""
    private var protocolVersion = "2025-03-26"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 18, 20, 18)
            setBackgroundColor(0xFFF5F6FA.toInt())
        }
        root.addView(TextView(this).apply {
            text = "✦ Plugin Manager"
            textSize = 24f
            setTextColor(0xFF20243A.toInt())
        })
        root.addView(TextView(this).apply {
            text = "เชื่อมต่อ MCP Server และตรวจสอบ Tools ที่ใช้งานได้"
            textSize = 13f
            setTextColor(0xFF697087.toInt())
        })
        nameInput = EditText(this).apply { hint = "ชื่อ Plugin เช่น My Tools"; setSingleLine(true) }
        urlInput = EditText(this).apply {
            hint = "MCP Server URL เช่น https://example.com/mcp"
            setSingleLine(true)
            inputType = 17
        }
        tokenInput = EditText(this).apply {
            hint = "Bearer Token (ถ้า Server ต้องใช้; เว้นว่างได้)"
            setSingleLine(true)
            inputType = 129
        }
        nameInput.setText(prefs.getString("name", ""))
        urlInput.setText(prefs.getString("url", ""))
        tokenInput.setText(prefs.getString("token", ""))
        root.addView(nameInput)
        root.addView(urlInput)
        root.addView(tokenInput)
        root.addView(Button(this).apply {
            text = "เชื่อมต่อและค้นหา Tools"
            setOnClickListener { connectServer() }
        })
        status = TextView(this).apply {
            text = "ยังไม่ได้เชื่อมต่อ"
            setTextColor(0xFF697087.toInt())
            setPadding(0, 12, 0, 12)
        }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "รายการ Tools"
            textSize = 18f
            setTextColor(0xFF20243A.toInt())
        })
        val scroll = ScrollView(this)
        toolsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(toolsBox)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Button(this).apply { text = "กลับ AI COUNCIL"; setOnClickListener { finish() } })
        setContentView(root)
    }

    private fun connectServer() {
        val label = nameInput.text.toString().trim().ifBlank { "MCP Plugin" }
        val address = urlInput.text.toString().trim()
        if (address.isBlank()) {
            urlInput.error = "กรุณากรอก MCP Server URL"
            return
        }
        val valid = runCatching { URL(address).protocol in listOf("http", "https") }.getOrDefault(false)
        if (!valid) {
            urlInput.error = "URL ต้องเป็น http:// หรือ https://"
            return
        }
        // Persist the credentials before initialize: rpc() reads the saved token for every request,
        // including the first initialize call.
        prefs.edit().putString("name", label).putString("url", address)
            .putString("token", tokenInput.text.toString().trim()).apply()
        status.text = "กำลังเชื่อมต่อ..."
        toolsBox.removeAllViews()
        io.execute {
            try {
                serverUrl = address
                sessionId = null
                val init = rpc("initialize", JSONObject()
                    .put("protocolVersion", "2025-03-26")
                    .put("capabilities", JSONObject())
                    .put("clientInfo", JSONObject().put("name", "AI COUNCIL Android").put("version", "0.2.0")))
                if (init.has("error")) throw IllegalStateException(init.optJSONObject("error")?.optString("message") ?: "Initialize failed")
                protocolVersion = init.optJSONObject("result")?.optString("protocolVersion")
                    ?.takeIf { it.isNotBlank() } ?: "2025-03-26"
                rpc("notifications/initialized", JSONObject(), notification = true)
                val result = rpc("tools/list", JSONObject())
                val toolList = result.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
                prefs.edit().putString("tools_json", toolList.toString()).apply()
                runOnUiThread {
                    status.text = "เชื่อมต่อแล้ว · พบ ${toolList.length()} Tools"
                    for (i in 0 until toolList.length()) {
                        val tool = toolList.optJSONObject(i) ?: continue
                        addTool(tool)
                    }
                    if (toolList.length() == 0) toolsBox.addView(TextView(this).apply { text = "Server นี้ยังไม่มี Tools" })
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "เชื่อมต่อไม่สำเร็จ: ${e.message}" }
            }
        }
    }

    private fun addTool(tool: JSONObject) {
        val toolName = tool.optString("name")
        val description = tool.optString("description", "ไม่มีคำอธิบาย")
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 10, 12, 10)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        card.addView(TextView(this).apply {
            text = toolName
            textSize = 16f
            setTextColor(0xFF34345A.toInt())
        })
        card.addView(TextView(this).apply {
            text = description
            textSize = 12f
            setTextColor(0xFF62677A.toInt())
        })
        card.addView(Button(this).apply {
            text = "ทดลองเรียก Tool"
            setOnClickListener { showCallDialog(toolName, tool.optJSONObject("inputSchema") ?: JSONObject()) }
        })
        val lp = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 }
        toolsBox.addView(card, lp)
    }

    private fun showCallDialog(toolName: String, schema: JSONObject) {
        val input = EditText(this).apply {
            hint = "ใส่ Arguments เป็น JSON เช่น {}"
            setText("{}")
            minLines = 3
            gravity = android.view.Gravity.TOP
        }
        AlertDialog.Builder(this)
            .setTitle("เรียก $toolName")
            .setMessage("Input schema: ${schema.toString().take(700)}")
            .setView(input)
            .setNegativeButton("ยกเลิก", null)
            .setPositiveButton("เรียก Tool") { _, _ ->
                val args = runCatching { JSONObject(input.text.toString()) }.getOrElse {
                    Toast.makeText(this, "JSON ไม่ถูกต้อง", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                status.text = "กำลังเรียก $toolName..."
                io.execute {
                    try {
                        val result = rpc("tools/call", JSONObject().put("name", toolName).put("arguments", args))
                        val pretty = result.toString(2)
                        runOnUiThread {
                            status.text = "เรียก $toolName สำเร็จ"
                            AlertDialog.Builder(this).setTitle("ผลลัพธ์: $toolName")
                                .setMessage(pretty.take(6000)).setPositiveButton("ปิด", null).show()
                        }
                    } catch (e: Exception) {
                        runOnUiThread { status.text = "Tool error: ${e.message}" }
                    }
                }
            }.show()
    }

    private fun rpc(method: String, params: JSONObject, notification: Boolean = false): JSONObject {
        val requestId = if (notification) null else ++rpcId
        val conn = (URL(serverUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            if (method != "initialize") {
                setRequestProperty("MCP-Protocol-Version", protocolVersion)
            }
            sessionId?.let { setRequestProperty("Mcp-Session-Id", it) }
            prefs.getString("token", "")?.takeIf { it.isNotBlank() }?.let {
                setRequestProperty("Authorization", "Bearer $it")
            }
        }
        try {
            val body = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params)
            requestId?.let { body.put("id", it) }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val sid = conn.getHeaderField("Mcp-Session-Id")
            if (!sid.isNullOrBlank()) sessionId = sid
            val code = conn.responseCode
            if (notification && code in 200..299) return JSONObject()
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${raw.take(400)}")
            val isEventStream = conn.contentType?.contains("text/event-stream", ignoreCase = true) == true
            if (!isEventStream) return if (raw.isBlank()) JSONObject() else JSONObject(raw.trim())
            val events = raw.split("\n\n").mapNotNull { block ->
                val data = block.lineSequence()
                    .filter { it.startsWith("data:") }
                    .joinToString("\n") { it.removePrefix("data:").trimStart() }
                data.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
            }
            return events.firstOrNull { it.opt("id")?.toString() == requestId?.toString() }
                ?: events.firstOrNull()
                ?: JSONObject()
        } finally {
            conn.disconnect()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }
}
