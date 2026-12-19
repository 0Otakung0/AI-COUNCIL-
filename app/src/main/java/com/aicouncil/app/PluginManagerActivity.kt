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
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 18)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 18)
        window.decorView.systemUiVisibility = 0
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            setBackgroundColor(0xFF090A12.toInt())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "⌘"
            textSize = 23f
            gravity = android.view.Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = rounded(0xFF8065E8.toInt(), 15)
        }
        header.addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        titleBox.addView(styledText("PLUGIN CORRIDOR", 19f, 0xFFF5F2FF.toInt(), true))
        titleBox.addView(styledText("MCP TOOLS & INTEGRATIONS", 9f, 0xFF969BB3.toInt(), true))
        header.addView(titleBox)
        root.addView(header)

        val intro = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(0xFF171A2B.toInt(), 18, 0xFF343052.toInt())
        }
        intro.addView(styledText("CONNECT YOUR TOOLS", 10f, 0xFFB9A9FF.toInt(), true))
        val explain = styledText("Give the Council a way to reach external tools and services.", 14f, 0xFFECEAF5.toInt(), false)
        explain.setPadding(0, dp(7), 0, 0)
        intro.addView(explain)
        root.addView(intro, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16); bottomMargin = dp(14) })

        val connectionCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(14))
            background = rounded(0xFF151827.toInt(), 18, 0xFF292D40.toInt())
        }
        connectionCard.addView(styledText("MCP SERVER", 10f, 0xFF969BB3.toInt(), true))
        nameInput = themedField("ชื่อ Plugin เช่น My Tools").apply { setSingleLine(true) }
        urlInput = themedField("MCP Server URL เช่น https://example.com/mcp").apply {
            setSingleLine(true)
            inputType = 17
        }
        tokenInput = themedField("Bearer Token (ถ้า Server ต้องใช้; เว้นว่างได้)").apply {
            setSingleLine(true)
            inputType = 129
        }
        nameInput.setText(prefs.getString("name", ""))
        urlInput.setText(prefs.getString("url", ""))
        tokenInput.setText(prefs.getString("token", ""))
        listOf(nameInput, urlInput, tokenInput).forEachIndexed { index, field ->
            connectionCard.addView(field, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = if (index == 0) dp(8) else dp(7)
            })
        }
        connectionCard.addView(Button(this).apply {
            text = "CONNECT & DISCOVER TOOLS  ↗"
            styleAction(this, true)
            setOnClickListener { connectServer() }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(connectionCard)

        status = styledText("ยังไม่ได้เชื่อมต่อ", 12f, 0xFF969BB3.toInt(), false)
        status.setPadding(dp(2), dp(13), dp(2), dp(13))
        root.addView(status)
        root.addView(styledText("AVAILABLE TOOLS", 10f, 0xFF969BB3.toInt(), true))
        val scroll = ScrollView(this)
        toolsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(9), 0, dp(9))
        }
        scroll.addView(toolsBox)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Button(this).apply {
            text = "←  BACK TO AI COUNCIL"
            styleAction(this, false)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int, stroke: Int? = null): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun styledText(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
        }

    private fun themedField(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        textSize = 13f
        setTextColor(0xFFF4F1FF.toInt())
        setHintTextColor(0xFF777D96.toInt())
        background = rounded(0xFF101320.toInt(), 12, 0xFF30344A.toInt())
        setPadding(dp(12), dp(9), dp(12), dp(9))
    }

    private fun styleAction(button: Button, primary: Boolean) {
        button.isAllCaps = false
        button.textSize = 10f
        button.setTypeface(null, android.graphics.Typeface.BOLD)
        button.setTextColor(if (primary) 0xFFFFFFFF.toInt() else 0xFFC9C3E7.toInt())
        button.background = rounded(
            if (primary) 0xFF8065E8.toInt() else 0xFF202337.toInt(),
            13,
            if (primary) 0xFF9B82FF.toInt() else 0xFF353A52.toInt()
        )
        button.minHeight = dp(44)
        button.minimumHeight = dp(44)
        button.setPadding(dp(12), 0, dp(12), 0)
        if (android.os.Build.VERSION.SDK_INT >= 21) button.stateListAnimator = null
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
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xFF171A27.toInt(), 16, 0xFF2C3044.toInt())
        }
        card.addView(styledText(toolName, 15f, 0xFFF2F0FA.toInt(), true))
        val detail = styledText(description, 12f, 0xFF969BB3.toInt(), false)
        detail.setPadding(0, dp(5), 0, dp(8))
        card.addView(detail)
        card.addView(Button(this).apply {
            text = "TEST TOOL"
            styleAction(this, false)
            setOnClickListener { showCallDialog(toolName, tool.optJSONObject("inputSchema") ?: JSONObject()) }
        })
        val lp = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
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
