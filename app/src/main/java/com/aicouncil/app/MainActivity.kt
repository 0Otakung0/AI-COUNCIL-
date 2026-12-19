package com.aicouncil.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("council", MODE_PRIVATE) }
    private lateinit var log: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var prompt: EditText
    private lateinit var status: TextView
    private lateinit var agent1Name: EditText
    private lateinit var agent1Role: EditText
    private lateinit var agent2Name: EditText
    private lateinit var agent2Role: EditText
    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var apiKey: EditText
    private lateinit var endpoint2: EditText
    private lateinit var model2: EditText
    private lateinit var apiKey2: EditText
    private lateinit var provider1: Spinner
    private lateinit var provider2: Spinner
    private lateinit var mode: Spinner
    private lateinit var bridgeUrlField: EditText
    private lateinit var bridgeTokenField: EditText
    private val bridgeScheduler = Executors.newSingleThreadScheduledExecutor()
    private var bridgePollingTask: ScheduledFuture<*>? = null
    private var busy = false
    private var pendingToolContext = ""
    private var skipToolPlannerOnce = false
    private var resumeCouncilAfterTool = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        loadSettings()
    }

    private fun buildUi() {
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 18)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 18)
        window.decorView.systemUiVisibility = 0
        setContentView(buildChatAgain())
    }

    private fun showChat() {
        prompt.visibility = View.VISIBLE
        scroll.visibility = View.VISIBLE
    }

    private fun showSettings() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(20))
            setBackgroundColor(0xFF090A12.toInt())
        }
        panel.addView(label("การตั้งค่า AI"))
        mode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Demo (ไม่เรียก AI ภายนอก)", "External AI · Provider Connectors"))
        }
        panel.addView(label("โหมดการทำงาน"))
        panel.addView(mode)
        agent1Name = field("ชื่อ Agent 1")
        agent1Role = field("บทบาท Agent 1")
        agent2Name = field("ชื่อ Agent 2")
        agent2Role = field("บทบาท Agent 2")
        panel.addView(label("สมาชิกคนที่ 1 · Connector"))
        provider1 = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("OpenAI-compatible", "Anthropic Claude", "Google Gemini"))
        }
        panel.addView(label("ประเภท Connector · สมาชิก 1"))
        panel.addView(provider1)
        endpoint = field("Endpoint สำหรับ OpenAI-compatible เท่านั้น")
        model = field("Model ID ของสมาชิก 1")
        apiKey = field("API Key ของสมาชิก 1 (ถ้าจำเป็น)")
        apiKey.inputType = 129
        panel.addView(label("สมาชิกคนที่ 2 · Connector"))
        provider2 = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("OpenAI-compatible", "Anthropic Claude", "Google Gemini"))
        }
        panel.addView(label("ประเภท Connector · สมาชิก 2"))
        panel.addView(provider2)
        endpoint2 = field("Endpoint สำหรับ OpenAI-compatible เท่านั้น (เว้นว่างเพื่อใช้ค่าของสมาชิก 1)")
        model2 = field("Model ID ของสมาชิก 2 (เว้นว่างเพื่อใช้ค่าเดียวกับคนที่ 1)")
        apiKey2 = field("API Key ของสมาชิก 2 (เว้นว่างเพื่อใช้ค่าเดียวกับคนที่ 1)")
        apiKey2.inputType = 129
        listOf(agent1Name, agent1Role, agent2Name, agent2Role, endpoint, model, apiKey, endpoint2, model2, apiKey2).forEach { panel.addView(it) }

        panel.addView(label("เชื่อมต่อ ChatGPT → AI COUNCIL"))
        bridgeUrlField = field("MCP Connector Base URL เช่น https://your-server.example.com")
        bridgeUrlField.setText(prefs.getString("bridge_url", ""))
        bridgeTokenField = field("Device Token สำหรับรับข้อความ")
        bridgeTokenField.inputType = 129
        bridgeTokenField.setText(readApiKey("bridge_token"))
        panel.addView(bridgeUrlField)
        panel.addView(bridgeTokenField)
        panel.addView(label("เมื่อเชื่อมต่อแล้ว แอปจะรับข้อความจาก MCP Connector อัตโนมัติขณะเปิดแอปอยู่ ต้องใช้ URL สาธารณะ HTTPS ของ Connector และ Device Token ที่ตั้งไว้บนเซิร์ฟเวอร์"))
        panel.addView(Button(this).apply {
            text = "บันทึกและทดสอบการเชื่อมต่อสมาชิก 1"
            styleAction(this, false)
            setOnClickListener { if (saveConnectorDraft(1)) testMemberConnection(1) }
        })
        panel.addView(Button(this).apply {
            text = "บันทึกและทดสอบการเชื่อมต่อสมาชิก 2"
            styleAction(this, false)
            setOnClickListener { if (saveConnectorDraft(2)) testMemberConnection(2) }
        })
        panel.addView(label("OpenAI-compatible ใช้ Endpoint ที่กำหนดเอง; Anthropic และ Gemini ใช้ Native API ของผู้ให้บริการและต้องใช้ API Key ของตนเอง. โควตา/ค่าใช้จ่ายขึ้นอยู่กับผู้ให้บริการ โปรดตรวจสอบก่อนใช้งาน."))
        val save = Button(this).apply {
            text = "บันทึกการตั้งค่า"
            styleAction(this, true)
            setOnClickListener {
                val endpointValue = endpoint.text.toString().trim()
                val endpoint2Value = endpoint2.text.toString().trim()
                for ((input, value) in listOf(endpoint to endpointValue, endpoint2 to endpoint2Value)) {
                    if (mode.selectedItemPosition == 1 && ((input === endpoint && provider1.selectedItemPosition == 0) || (input === endpoint2 && provider2.selectedItemPosition == 0)) && value.isNotEmpty()) {
                        val valid = runCatching {
                            val parsed = URL(value)
                            parsed.protocol == "http" || parsed.protocol == "https"
                        }.getOrDefault(false)
                        if (!valid) {
                            input.error = "URL ต้องขึ้นต้นด้วย http:// หรือ https://"
                            return@setOnClickListener
                        }
                    }
                }
                if (mode.selectedItemPosition == 1) {
                    if (model.text.toString().isBlank()) {
                        model.error = "กรุณาระบุ Model ID ของสมาชิกคนที่ 1"
                        return@setOnClickListener
                    }
                    if (provider1.selectedItemPosition == 0 && endpointValue.isBlank()) {
                        endpoint.error = "กรุณาระบุ Endpoint ของสมาชิกคนที่ 1"
                        return@setOnClickListener
                    }
                    if (provider1.selectedItemPosition != 0 && apiKey.text.toString().isBlank()) {
                        apiKey.error = "กรุณาระบุ API Key ของผู้ให้บริการนี้"
                        return@setOnClickListener
                    }
                    val member2UsesDifferentProvider = provider2.selectedItemPosition != provider1.selectedItemPosition
                    if (member2UsesDifferentProvider) {
                        if (model2.text.toString().isBlank()) {
                            model2.error = "กรุณาระบุ Model ID ของสมาชิกคนที่ 2"
                            return@setOnClickListener
                        }
                        if (provider2.selectedItemPosition == 0 && endpoint2Value.isBlank()) {
                            endpoint2.error = "กรุณาระบุ Endpoint ของสมาชิกคนที่ 2"
                            return@setOnClickListener
                        }
                        if (provider2.selectedItemPosition != 0 && apiKey2.text.toString().isBlank()) {
                            apiKey2.error = "กรุณาระบุ API Key ของสมาชิกคนที่ 2"
                            return@setOnClickListener
                        }
                    }
                }
                val bridgeUrlValue = bridgeUrlField.text.toString().trim().trimEnd('/')
                if (bridgeUrlValue.isNotBlank()) {
                    val validBridge = runCatching {
                        val parsed = URL(bridgeUrlValue)
                        parsed.protocol == "https" || parsed.protocol == "http"
                    }.getOrDefault(false)
                    if (!validBridge) {
                        bridgeUrlField.error = "URL ต้องเป็น http:// หรือ https://"
                        return@setOnClickListener
                    }
                }
                if (!storeApiKey("bridge_token", bridgeTokenField.text.toString().trim())) {
                    Toast.makeText(this@MainActivity, "ไม่สามารถเข้ารหัส Device Token ได้", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                prefs.edit().putString("bridge_url", bridgeUrlValue).apply()
                if (!storeApiKey("key", apiKey.text.toString()) || !storeApiKey("key2", apiKey2.text.toString())) {
                    Toast.makeText(this@MainActivity, "ไม่สามารถเข้ารหัส API Key บนอุปกรณ์นี้ได้ จึงยังไม่ได้บันทึกกุญแจ", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                prefs.edit()
                    .putInt("mode", mode.selectedItemPosition)
                    .putString("a1n", agent1Name.text.toString())
                    .putString("a1r", agent1Role.text.toString())
                    .putString("a2n", agent2Name.text.toString())
                    .putString("a2r", agent2Role.text.toString())
                    .putInt("provider1", provider1.selectedItemPosition)
                    .putInt("provider2", provider2.selectedItemPosition)
                    .putString("endpoint", endpointValue)
                    .putString("model", model.text.toString())
                    .remove("key")
                    .putString("endpoint2", endpoint2Value)
                    .putString("model2", model2.text.toString().trim())
                    .remove("key2").apply()
                status.text = if (mode.selectedItemPosition == 0) "● Demo mode" else "● External AI connectors"
                Toast.makeText(this@MainActivity, "บันทึกแล้ว", Toast.LENGTH_SHORT).show()
                setContentView(buildChatAgain())
            }
        }
        // Restore saved settings whenever the settings screen is opened.
        mode.setSelection(prefs.getInt("mode", 0).coerceIn(0, 1))
        provider1.setSelection(prefs.getInt("provider1", 0).coerceIn(0, 2))
        provider2.setSelection(prefs.getInt("provider2", prefs.getInt("provider1", 0)).coerceIn(0, 2))
        agent1Name.setText(prefs.getString("a1n", "Analyst"))
        agent1Role.setText(prefs.getString("a1r", "วิเคราะห์โจทย์และเสนอแนวทาง"))
        agent2Name.setText(prefs.getString("a2n", "Critic"))
        agent2Role.setText(prefs.getString("a2r", "ตรวจสอบเหตุผลและหาจุดอ่อน"))
        endpoint.setText(prefs.getString("endpoint", ""))
        model.setText(prefs.getString("model", ""))
        apiKey.setText(readApiKey("key"))
        endpoint2.setText(prefs.getString("endpoint2", ""))
        model2.setText(prefs.getString("model2", ""))
        apiKey2.setText(readApiKey("key2"))

        panel.addView(save)
        val back = Button(this).apply { text = "กลับวงสนทนา"; styleAction(this, false); setOnClickListener { setContentView(buildChatAgain()) } }
        panel.addView(back)
        setContentView(ScrollView(this).apply { setBackgroundColor(0xFF090A12.toInt()); addView(panel) })
    }

    private fun saveConnectorDraft(memberIndex: Int): Boolean {
        val targetEndpoint = if (memberIndex == 1) endpoint.text.toString().trim() else endpoint2.text.toString().trim()
        val targetModel = if (memberIndex == 1) model.text.toString().trim() else model2.text.toString().trim()
        val targetKey = if (memberIndex == 1) apiKey.text.toString() else apiKey2.text.toString()
        val provider = if (memberIndex == 1) provider1.selectedItemPosition else provider2.selectedItemPosition
        val useMember1Fallback = memberIndex == 2 && provider == prefs.getInt("provider1", 0)
        val effectiveEndpoint = targetEndpoint.ifBlank {
            if (useMember1Fallback) prefs.getString("endpoint", "")?.trim().orEmpty() else ""
        }
        val effectiveModel = targetModel.ifBlank {
            if (useMember1Fallback) prefs.getString("model", "")?.trim().orEmpty() else ""
        }
        val effectiveKey = targetKey.ifBlank {
            if (useMember1Fallback) readApiKey("key").trim() else ""
        }
        if (effectiveModel.isBlank() || (provider == 0 && effectiveEndpoint.isBlank()) || (provider != 0 && effectiveKey.isBlank())) {
            Toast.makeText(this, "กรุณากรอก Model ID และข้อมูลเชื่อมต่อที่จำเป็นของสมาชิกนี้ก่อน", Toast.LENGTH_LONG).show()
            return false
        }
        if (provider == 0) {
            val valid = runCatching {
                val parsed = URL(effectiveEndpoint)
                parsed.protocol == "http" || parsed.protocol == "https"
            }.getOrDefault(false)
            if (!valid) {
                Toast.makeText(this, "Endpoint ต้องเป็น URL แบบ http:// หรือ https://", Toast.LENGTH_LONG).show()
                return false
            }
        }
        if (!storeApiKey(if (memberIndex == 1) "key" else "key2", targetKey)) {
            Toast.makeText(this, "ไม่สามารถเข้ารหัส API Key บนอุปกรณ์นี้ได้", Toast.LENGTH_LONG).show()
            return false
        }
        val edit = prefs.edit()
        if (memberIndex == 1) edit.putInt("provider1", provider).putString("endpoint", targetEndpoint).putString("model", targetModel).remove("key")
        else edit.putInt("provider2", provider).putString("endpoint2", targetEndpoint).putString("model2", targetModel).remove("key2")
        edit.apply()
        Toast.makeText(this, "บันทึกการเชื่อมต่อสมาชิก $memberIndex แล้ว", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun testMemberConnection(memberIndex: Int) {
        status.text = "กำลังทดสอบการเชื่อมต่อสมาชิก $memberIndex..."
        io.execute {
            try {
                val response = callModel("Connection Test", "ทดสอบการเชื่อมต่อ ตอบกลับเพียงคำว่า CONNECTED", "โปรดตอบกลับด้วยคำว่า CONNECTED เท่านั้น", emptyList(), memberIndex)
                runOnUiThread {
                    status.text = "● สมาชิก $memberIndex เชื่อมต่อสำเร็จ"
                    AlertDialog.Builder(this).setTitle("ทดสอบสำเร็จ")
                        .setMessage("ได้รับคำตอบจาก Model:\n\n" + response.take(1200))
                        .setPositiveButton("ตกลง", null).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "● ทดสอบสมาชิก $memberIndex ไม่สำเร็จ"
                    AlertDialog.Builder(this).setTitle("เชื่อมต่อไม่สำเร็จ")
                        .setMessage(e.message ?: "ไม่ทราบสาเหตุ")
                        .setPositiveButton("ตกลง", null).show()
                }
            }
        }
    }
    private fun buildChatAgain(): View {
        val bg = 0xFF090A12.toInt()
        val panel = 0xFF151827.toInt()
        val accent = 0xFF9B82FF.toInt()
        val muted = 0xFF969BB3.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            setBackgroundColor(bg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "✦"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = rounded(accent, 15)
        }
        header.addView(mark, LinearParams(dp(46), dp(46)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brand.addView(styledText("AI COUNCIL", 20f, 0xFFF5F2FF.toInt(), true))
        brand.addView(styledText("THE INTELLIGENCE ROOM", 9f, muted, true))
        header.addView(brand, LinearParams(0, -2, 1f))
        val state = TextView(this).apply {
            text = if (prefs.getInt("mode", 0) == 0) "●  DEMO MODE" else "●  EXTERNAL AI"
            textSize = 10f
            setTextColor(0xFF71DDB0.toInt())
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(0xFF172B29.toInt(), 30, 0xFF285447.toInt())
        }
        status = state
        header.addView(state)
        root.addView(header)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = rounded(0xFF171A2B.toInt(), 22, 0xFF343052.toInt())
        }
        val heroLabel = styledText("COUNCIL SESSION  /  001", 10f, accent, true)
        hero.addView(heroLabel)
        val heroTitle = styledText("Bring an idea.\nGet multiple perspectives.", 23f, 0xFFF7F5FF.toInt(), true)
        heroTitle.setPadding(0, dp(9), 0, dp(6))
        hero.addView(heroTitle)
        hero.addView(styledText("Two AI minds. One shared discussion.", 12f, muted, false))
        val heroParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18); bottomMargin = dp(18) }
        root.addView(hero, heroParams)

        root.addView(styledText("COUNCIL MEMBERS", 10f, muted, true))
        val members = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val p1 = prefs.getInt("provider1", 0).coerceIn(0, 2)
        val p2 = prefs.getInt("provider2", p1).coerceIn(0, 2)
        val providers = listOf("OPENAI COMPATIBLE", "ANTHROPIC", "GOOGLE GEMINI")
        fun memberCard(name: String, role: String, provider: String, number: String): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(13), dp(12), dp(13))
                background = rounded(panel, 18, 0xFF292D40.toInt())
            }
            card.addView(styledText(number, 9f, accent, true))
            val n = styledText(name, 15f, 0xFFF2F0FA.toInt(), true)
            n.setPadding(0, dp(6), 0, dp(3))
            card.addView(n)
            card.addView(styledText(role, 10f, muted, false))
            val providerText = styledText(provider, 8f, 0xFFB9A9FF.toInt(), true)
            providerText.setPadding(0, dp(9), 0, 0)
            card.addView(providerText)
            return card
        }
        val member1 = memberCard(
            prefs.getString("a1n", "Analyst") ?: "Analyst",
            prefs.getString("a1r", "Analysis & strategy") ?: "Analysis & strategy",
            providers[p1], "01  /  ANALYST"
        )
        val member2 = memberCard(
            prefs.getString("a2n", "Critic") ?: "Critic",
            prefs.getString("a2r", "Review & challenge") ?: "Review & challenge",
            providers[p2], "02  /  REVIEWER"
        )
        members.addView(member1, LinearParams(0, -2, 1f))
        members.addView(Space(this), LinearParams(dp(10), 1))
        members.addView(member2, LinearParams(0, -2, 1f))
        val memberParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); bottomMargin = dp(16) }
        root.addView(members, memberParams)

        val section = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        section.addView(styledText("MEETING TRANSCRIPT", 10f, muted, true), LinearParams(0, -2, 1f))
        section.addView(styledText("LIVE WORKSPACE", 9f, 0xFF71DDB0.toInt(), true))
        root.addView(section)

        scroll = ScrollView(this).apply { isFillViewport = true }
        log = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        scroll.addView(log)
        root.addView(scroll, LinearParams(-1, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(0xFF171A27.toInt(), 20, 0xFF30344A.toInt())
        }
        prompt = EditText(this).apply {
            hint = "What should the Council think about?"
            minLines = 2
            maxLines = 4
            textSize = 14f
            setTextColor(0xFFF4F1FF.toInt())
            setHintTextColor(0xFF777D96.toInt())
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(0xFF101320.toInt(), 13, 0xFF292E42.toInt())
        }
        composer.addView(prompt)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tools = Button(this).apply {
            text = "＋  PLUGINS"
            styleAction(this, false)
            setOnClickListener { showPluginTools() }
        }
        val clear = Button(this).apply {
            text = "CLEAR"
            styleAction(this, false)
            setOnClickListener { log.removeAllViews(); addMessage("AI COUNCIL", "เริ่มวงสนทนาใหม่แล้ว") }
        }
        val send = Button(this).apply {
            text = "START MEETING  ↗"
            styleAction(this, true)
            setOnClickListener { startCouncil() }
        }
        controls.addView(tools, LinearParams(-2, dp(48)))
        controls.addView(clear, LinearParams(-2, dp(48)))
        controls.addView(Space(this), LinearParams(0, 1, 1f))
        controls.addView(send, LinearParams(-2, dp(48)))
        val controlParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        composer.addView(controls, controlParams)
        val composerParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        root.addView(composer, composerParams)

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(9), 0, 0)
        }
        val meeting = Button(this).apply {
            text = "◉  MEETING"
            styleAction(this, true)
            setOnClickListener { setContentView(buildChatAgain()) }
        }
        val settings = Button(this).apply {
            text = "⚙  SETTINGS"
            styleAction(this, false)
            setOnClickListener { showSettings() }
        }
        val plugins = Button(this).apply {
            text = "⌘  PLUGINS"
            styleAction(this, false)
            setOnClickListener { startActivity(android.content.Intent(this@MainActivity, PluginManagerActivity::class.java)) }
        }
        nav.addView(meeting, LinearParams(0, dp(44), 1f))
        nav.addView(settings, LinearParams(0, dp(44), 1f))
        nav.addView(plugins, LinearParams(0, dp(44), 1f))
        root.addView(nav)

        addMessage("AI COUNCIL", "ห้องประชุมพร้อมแล้ว เลือกประเด็นที่อยากให้สมาชิกช่วยกันคิดได้เลย")
        return root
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

    private fun loadSettings() {
        // Settings are loaded when opening the settings page; keep defaults useful for first launch.
        status.text = if (prefs.getInt("mode", 0) == 0) "● Demo mode" else "● External AI connectors"
    }

    private fun storeApiKey(name: String, value: String): Boolean {
        return runCatching {
            val editor = prefs.edit()
            if (value.isBlank()) {
                editor.remove("${name}_encrypted").remove("${name}_iv").remove(name).apply()
                return@runCatching
            }
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val alias = "ai_council_${name}"
            val secret = (keyStore.getKey(alias, null) as? SecretKey) ?: run {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                generator.init(
                    KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build()
                )
                generator.generateKey()
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret)
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            editor.putString("${name}_encrypted", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("${name}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .remove(name)
                .apply()
        }.isSuccess
    }

    private fun readApiKey(name: String): String {
        val encrypted = prefs.getString("${name}_encrypted", null)
        val iv = prefs.getString("${name}_iv", null)
        if (!encrypted.isNullOrBlank() && !iv.isNullOrBlank()) {
            return runCatching {
                val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                val secret = keyStore.getKey("ai_council_${name}", null) as SecretKey
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    secret,
                    javax.crypto.spec.GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
                )
                String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)), Charsets.UTF_8)
            }.getOrDefault("")
        }

        // One-time migration for API keys saved by older app versions.
        val legacy = prefs.getString(name, "").orEmpty()
        if (legacy.isNotBlank() && storeApiKey(name, legacy)) return legacy
        return ""
    }

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setSingleLine(false)
        maxLines = 2
        textSize = 14f
        setTextColor(0xFFF4F1FF.toInt())
        setHintTextColor(0xFF777D96.toInt())
        background = rounded(0xFF151827.toInt(), 12, 0xFF30344A.toInt())
        setPadding(dp(12), dp(9), dp(12), dp(9))
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 14f
        setTextColor(0xFFECEAF5.toInt())
        setPadding(2, dp(10), 2, dp(7))
    }

    private fun addMessage(who: String, body: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xFF171A27.toInt(), 16, 0xFF2C3044.toInt())
        }
        card.addView(TextView(this).apply { text = who; textSize = 12f; setTypeface(null, android.graphics.Typeface.BOLD); setTextColor(0xFFB8A7FF.toInt()) })
        card.addView(TextView(this).apply { text = body; textSize = 14f; setTextColor(0xFFECEAF5.toInt()); setPadding(0, dp(6), 0, 0) })
        val gap = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        log.addView(card, gap)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showPluginTools() {
        val raw = getSharedPreferences("council_plugins", MODE_PRIVATE).getString("tools_json", "[]") ?: "[]"
        val tools = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        if (tools.length() == 0) {
            AlertDialog.Builder(this).setTitle("ยังไม่มี Plugin Tools")
                .setMessage("ไปที่หน้า Plugins เชื่อมต่อ MCP Server และค้นหา Tools ก่อน")
                .setPositiveButton("เปิด Plugins") { _, _ -> startActivity(android.content.Intent(this, PluginManagerActivity::class.java)) }
                .setNegativeButton("ปิด", null).show()
            return
        }
        val names = Array(tools.length()) { i ->
            val item = tools.optJSONObject(i)
            "${item?.optString("name")} — ${item?.optString("description", "").orEmpty()}".take(110)
        }
        AlertDialog.Builder(this).setTitle("เลือก Plugin Tool")
            .setItems(names) { _, which ->
                val tool = tools.optJSONObject(which) ?: return@setItems
                val toolName = tool.optString("name")
                val schema = tool.optJSONObject("inputSchema") ?: JSONObject()
                val argsInput = EditText(this).apply { setText("{}"); minLines = 3; gravity = Gravity.TOP; hint = "Tool arguments (JSON)" }
                AlertDialog.Builder(this).setTitle("อนุมัติการเรียก $toolName")
                    .setMessage("ตรวจสอบ Arguments ก่อนเรียก Tool: ${schema.toString().take(900)}")
                    .setView(argsInput).setNegativeButton("ยกเลิก", null)
                    .setPositiveButton("อนุมัติและเรียก") { _, _ ->
                        val args = runCatching { JSONObject(argsInput.text.toString()) }.getOrElse {
                            Toast.makeText(this, "JSON ไม่ถูกต้อง", Toast.LENGTH_SHORT).show()
                            return@setPositiveButton
                        }
                        val validation = validateToolArguments(schema, args)
                        if (validation != null) {
                            argsInput.error = validation
                            Toast.makeText(this, validation, Toast.LENGTH_LONG).show()
                            return@setPositiveButton
                        }
                        callPluginTool(toolName, args)
                    }.show()
            }.setNegativeButton("ยกเลิก", null).show()
    }

    private fun validateToolArguments(schema: JSONObject, args: JSONObject): String? {
        val required = schema.optJSONArray("required") ?: JSONArray()
        for (i in 0 until required.length()) {
            val key = required.optString(i)
            if (key.isNotBlank() && !args.has(key)) {
                return "ขาดค่า '$key' ซึ่งเป็นข้อมูลที่ Tool ต้องการ"
            }
        }
        val properties = schema.optJSONObject("properties") ?: return null
        for (key in args.keys()) {
            val expected = properties.optJSONObject(key)?.optString("type").orEmpty()
            val value = args.opt(key)
            val valid = when (expected) {
                "string" -> value is String
                "number" -> value is Number
                "integer" -> value is Int || value is Long
                "boolean" -> value is Boolean
                "object" -> value is JSONObject
                "array" -> value is JSONArray
                else -> true
            }
            if (!valid) return "ค่า '$key' ต้องเป็น $expected"
        }
        return null
    }

    private fun callPluginTool(toolName: String, args: JSONObject) {
        val server = getSharedPreferences("council_plugins", MODE_PRIVATE)
        val address = server.getString("url", "")?.trim().orEmpty()
        if (address.isBlank()) { Toast.makeText(this, "กรุณาเชื่อมต่อ MCP Server ก่อน", Toast.LENGTH_SHORT).show(); return }
        status.text = "กำลังเรียก Plugin Tool: $toolName..."
        io.execute {
            try {
                var session: String? = null
                var protocol = "2025-03-26"
                fun rpc(method: String, params: JSONObject, notification: Boolean = false): JSONObject {
                    val conn = (URL(address).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; connectTimeout = 12000; readTimeout = 30000; doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("Accept", "application/json, text/event-stream")
                        if (method != "initialize") setRequestProperty("MCP-Protocol-Version", protocol)
                        session?.let { setRequestProperty("Mcp-Session-Id", it) }
                        server.getString("token", "")?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Authorization", "Bearer $it") }
                    }
                    try {
                        val body = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params)
                        if (!notification) body.put("id", 1)
                        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                        conn.getHeaderField("Mcp-Session-Id")?.takeIf { it.isNotBlank() }?.let { session = it }
                        val code = conn.responseCode
                        if (notification && code in 200..299) return JSONObject()
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                        if (code !in 200..299) throw IllegalStateException("HTTP $code: ${raw.take(400)}")
                        if (conn.contentType?.contains("text/event-stream", true) == true) {
                            val events = raw.split("\n\n").mapNotNull { block ->
                                val data = block.lineSequence()
                                    .filter { it.startsWith("data:") }
                                    .joinToString("\n") { it.removePrefix("data:").trimStart() }
                                data.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                            }
                            return events.firstOrNull { it.opt("id")?.toString() == "1" }
                                ?: events.firstOrNull()
                                ?: JSONObject()
                        }
                        return if (raw.isBlank()) JSONObject() else JSONObject(raw.trim())
                    } finally { conn.disconnect() }
                }
                val init = rpc("initialize", JSONObject().put("protocolVersion", protocol).put("capabilities", JSONObject())
                    .put("clientInfo", JSONObject().put("name", "AI COUNCIL Android").put("version", "0.3.0")))
                if (init.has("error")) throw IllegalStateException(init.optJSONObject("error")?.optString("message") ?: "MCP initialize failed")
                protocol = init.optJSONObject("result")?.optString("protocolVersion")?.takeIf { it.isNotBlank() } ?: protocol
                rpc("notifications/initialized", JSONObject(), true)
                val result = rpc("tools/call", JSONObject().put("name", toolName).put("arguments", args))
                if (result.has("error")) throw IllegalStateException(result.optJSONObject("error")?.optString("message") ?: "Tool call failed")
                val pretty = result.toString(2).take(6000)
                runOnUiThread {
                    pendingToolContext = pretty
                    status.text = "Tool $toolName ทำงานแล้ว · ส่งผลกลับเข้าห้องประชุม"
                    addMessage("Plugin Tool · $toolName", pretty)
                    if (resumeCouncilAfterTool) {
                        resumeCouncilAfterTool = false
                        skipToolPlannerOnce = true
                        Toast.makeText(this, "ส่งผล Tool กลับเข้า AI COUNCIL แล้ว", Toast.LENGTH_SHORT).show()
                        startCouncil()
                    } else {
                        Toast.makeText(this, "ผลลัพธ์พร้อมใช้ในการประชุมครั้งถัดไป", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) { runOnUiThread { resumeCouncilAfterTool = false; status.text = "Plugin Tool error: ${e.message}"; addMessage("Plugin Tool error", e.message ?: "เรียก Tool ไม่สำเร็จ") } }
        }
    }

    private fun startCouncil() {
        val typedTopic = prompt.text.toString().trim()
        if (typedTopic.isEmpty()) {
            Toast.makeText(this, "กรุณาพิมพ์โจทย์ก่อน", Toast.LENGTH_SHORT).show()
            return
        }
        if (busy) return
        val toolContext = pendingToolContext
        val topic = if (toolContext.isBlank()) typedTopic else "$typedTopic\n\nผลลัพธ์จาก Plugin Tool ที่ผู้ใช้อนุมัติ:\n$toolContext"
        // Consume the tool result only after the request has passed validation.
        pendingToolContext = ""
        busy = true
        val s = prefs
        val a1 = s.getString("a1n", "Analyst") ?: "Analyst"
        val r1 = s.getString("a1r", "วิเคราะห์โจทย์และเสนอแนวทาง") ?: ""
        val a2 = s.getString("a2n", "Critic") ?: "Critic"
        val r2 = s.getString("a2r", "ตรวจสอบเหตุผลและหาจุดอ่อน") ?: ""
        val local = s.getInt("mode", 0) == 1
        addMessage("คุณ", topic)
        addMessage("AI COUNCIL", "กำลังตรวจสอบโจทย์และเตรียมวงสนทนา...")
        io.execute {
            try {
                // The model may suggest a connected MCP tool, but execution always requires user approval.
                if (local && !skipToolPlannerOnce) {
                    val rawTools = getSharedPreferences("council_plugins", MODE_PRIVATE).getString("tools_json", "[]") ?: "[]"
                    val availableTools = runCatching { JSONArray(rawTools) }.getOrElse { JSONArray() }
                    if (availableTools.length() > 0) {
                        val catalog = JSONArray()
                        for (i in 0 until availableTools.length()) {
                            val item = availableTools.optJSONObject(i) ?: continue
                            catalog.put(JSONObject().put("name", item.optString("name"))
                                .put("description", item.optString("description", ""))
                                .put("inputSchema", item.optJSONObject("inputSchema") ?: JSONObject()))
                        }
                        val plannerPrompt = "โจทย์ผู้ใช้:\n" + topic + "\n\nTools ที่เชื่อมต่อ:\n" + catalog.toString() +
                            "\n\nตอบเป็น JSON เท่านั้น: " + """{"action":"call_tool","tool":"ชื่อจากรายการเท่านั้น","arguments":{},"reason":"เหตุผล"} หรือ {"action":"answer"} หากไม่จำเป็นต้องใช้ Tool"""
                        val plannerText = callModel("Tool Planner", "เลือก Tool ที่จำเป็น ห้ามแต่งชื่อหรือ arguments", plannerPrompt, emptyList())
                        val jsonText = plannerText.substringAfter("{", "").let { "{" + it.substringBeforeLast("}", "") + "}" }
                        val plan = runCatching { JSONObject(jsonText) }.getOrNull()
                        if (plan?.optString("action") == "call_tool") {
                            val selectedName = plan.optString("tool")
                            val selectedTool = (0 until availableTools.length()).mapNotNull { availableTools.optJSONObject(it) }
                                .firstOrNull { it.optString("name") == selectedName }
                            if (selectedTool != null) {
                                val args = plan.optJSONObject("arguments") ?: JSONObject()
                                val schema = selectedTool.optJSONObject("inputSchema") ?: JSONObject()
                                val validation = validateToolArguments(schema, args)
                                if (validation != null) {
                                    runOnUiThread {
                                        addMessage("Tool Planner", "ข้อเสนอ Tool ยังมีข้อมูลไม่ครบ: $validation")
                                    }
                                } else {
                                    val schemaText = schema.toString().take(900)
                                    val reason = plan.optString("reason", "Agent แนะนำ Tool นี้")
                                    runOnUiThread {
                                        busy = false
                                        AlertDialog.Builder(this@MainActivity)
                                            .setTitle("Agent แนะนำ Plugin Tool")
                                            .setMessage("Tool: " + selectedName + "\nเหตุผล: " + reason +
                                                "\n\nInput schema: " + schemaText + "\n\nArguments ที่ Agent เสนอ: " + args.toString())
                                            .setNegativeButton("ไม่ใช้ Tool") { _, _ -> startCouncilWithoutPlanner(topic) }
                                            .setPositiveButton("อนุมัติ Tool") { _, _ ->
                                                resumeCouncilAfterTool = true
                                                callPluginTool(selectedName, args)
                                            }
                                            .setOnCancelListener { busy = false }
                                            .show()
                                    }
                                    return@execute
                                }
                            }
                        }
                    }
                }
                skipToolPlannerOnce = false
                val first = if (local) callModel(
                    a1, r1,
                    "ช่วงที่ 1 — วิเคราะห์อิสระ\nโจทย์: $topic\n\nในบทบาท $r1 วิเคราะห์เป้าหมาย ข้อเท็จจริงที่ทราบ สมมติฐาน ข้อจำกัด และเสนอแนวทางเริ่มต้น พร้อมระบุสิ่งที่ยังไม่แน่ใจ",
                    emptyList()
                ) else "ข้อเสนอเริ่มต้น: แบ่งโจทย์ออกเป็นเป้าหมายหลัก วิเคราะห์ข้อจำกัด และเลือกแนวทางที่ทำได้จริงสำหรับ: $topic"
                runOnUiThread { addMessage(a1, "ช่วงที่ 1 · วิเคราะห์\n$first") }

                val secondPrompt = "หัวข้อ: $topic\nข้อเสนอจาก $a1:\n$first\n\nช่วงที่ 2 — ตรวจสอบอย่างเป็นอิสระ\nในบทบาท $r2 ($a2) โปรดตรวจสอบเหตุผลและหลักฐานของข้อเสนอนี้ ชี้จุดแข็ง จุดอ่อน ความเสี่ยง สมมติฐานที่อาจผิด และเสนอทางเลือกที่ดีกว่า อย่าเห็นด้วยเพียงเพื่อเอาใจ"
                val second = if (local) callModel(
                    a2, r2, secondPrompt,
                    listOf(JSONObject().put("role", "assistant").put("content", first)), 2
                ) else "ข้อวิจารณ์: แนวทางแรกมีเป้าหมายชัดเจน แต่ควรตรวจสอบทรัพยากร ความเสี่ยง และเกณฑ์วัดผลเพิ่มเติม อีกทางเลือกคือทดลองขนาดเล็กและเปรียบเทียบผลก่อนตัดสินใจ"
                runOnUiThread { addMessage(a2, "ช่วงที่ 2 · ตรวจสอบและโต้แย้ง\n$second") }

                val finalPrompt = "โจทย์หลัก: $topic\n\nข้อเสนอเริ่มต้นจาก $a1:\n$first\n\nข้อวิจารณ์จาก $a2:\n$second\n\nช่วงที่ 3 — ปรับปรุงและสรุป\nกลับไปทำหน้าที่ $r1 ในฐานะ $a1 พิจารณาข้อวิจารณ์อย่างจริงจัง ระบุว่าประเด็นใดควรยอมรับหรือไม่เห็นด้วยพร้อมเหตุผล แล้วจัดทำข้อเสนอฉบับปรับปรุงที่นำไปใช้ได้จริง สรุปเป็น: (1) ข้อสรุป (2) เหตุผลสำคัญ (3) ความเสี่ยง/สิ่งที่ยังไม่รู้ (4) ขั้นตอนถัดไป ห้ามแต่งข้อมูลหรืออ้างว่ามีหลักฐานที่ไม่ได้ให้มา"
                val finalAnswer = if (local) callModel(
                    a1, r1, finalPrompt,
                    listOf(
                        JSONObject().put("role", "assistant").put("content", first),
                        JSONObject().put("role", "user").put("content", "คำวิจารณ์จาก $a2: $second")
                    )
                ) else "ข้อสรุปฉบับปรับปรุง: นำข้อเสนอเริ่มต้นมาปรับตามคำวิจารณ์ โดยตรวจสอบทรัพยากรและความเสี่ยงก่อนลงมือ กำหนดเกณฑ์วัดผล และเริ่มจากการทดลองขนาดเล็ก สิ่งที่ยังไม่แน่ใจต้องตรวจสอบเพิ่มเติมก่อนตัดสินใจ"
                runOnUiThread {
                    addMessage(a1, "ช่วงที่ 3 · ข้อเสนอฉบับปรับปรุง\n$finalAnswer")
                    addMessage("AI COUNCIL — มติที่ประชุม", "ประชุมครบ 3 ช่วงแล้ว\n\n• วิเคราะห์โจทย์\n• ตรวจสอบและโต้แย้ง\n• ปรับข้อเสนอและสรุป\n\nนี่คือข้อเสนอจากสมาชิก AI ไม่ใช่การยืนยันว่าข้อมูลทุกข้อถูกต้อง ควรตรวจสอบข้อเท็จจริงสำคัญก่อนนำไปใช้")
                    busy = false
                }
            } catch (e: Exception) {
                runOnUiThread { addMessage("ข้อผิดพลาด", e.message ?: "ไม่สามารถเชื่อมต่อ AI ได้"); busy = false }
            }
        }
    }

    private fun startCouncilWithoutPlanner(topic: String) {
        // The declined suggestion is not executed; the next round proceeds normally.
        pendingToolContext = ""
        skipToolPlannerOnce = true
        val typed = prompt.text.toString().trim()
        if (typed.isBlank()) prompt.setText(topic.substringBefore("\n\nผลลัพธ์จาก Plugin Tool"))
        startCouncil()
    }

    private fun callModel(name: String, role: String, userPrompt: String, prior: List<JSONObject>, memberIndex: Int = 1): String {
        val useSecond = memberIndex == 2
        val provider1Index = prefs.getInt("provider1", 0)
        val savedProvider2 = prefs.getInt("provider2", -1)
        val providerIndex = if (useSecond && savedProvider2 >= 0) savedProvider2 else provider1Index
        val adapter: AIProviderAdapter = when (providerIndex) {
            1 -> AnthropicAdapter()
            2 -> GeminiAdapter()
            else -> OpenAICompatibleAdapter()
        }
        val member2UsesDifferentProvider = useSecond && providerIndex != provider1Index
        val configuredEndpoint = if (useSecond) prefs.getString("endpoint2", "")?.trim().orEmpty() else ""
        val modelName = (if (useSecond) prefs.getString("model2", "")?.takeIf { it.isNotBlank() } else null)
            ?: if (!member2UsesDifferentProvider) prefs.getString("model", "")?.trim().orEmpty() else ""
        val memberKey = (if (useSecond) readApiKey("key2").takeIf { it.isNotBlank() } else null)
            ?: if (!member2UsesDifferentProvider) readApiKey("key").trim() else ""
        if (modelName.isBlank()) throw IllegalStateException("กรุณาตั้งค่า Model ID ของสมาชิกนี้ก่อน")
        if (providerIndex != 0 && memberKey.isBlank()) throw IllegalStateException("กรุณากรอก API Key ของผู้ให้บริการนี้")
        val endpointForMember = if (useSecond) {
            configuredEndpoint.ifBlank {
                if (!member2UsesDifferentProvider) prefs.getString("endpoint", "")?.trim().orEmpty() else ""
            }
        } else {
            prefs.getString("endpoint", "")?.trim().orEmpty()
        }
        val urlText = adapter.resolveEndpoint(endpointForMember, modelName)
        val parsedUrl = URL(urlText)
        if (parsedUrl.protocol !in listOf("http", "https")) {
            throw IllegalStateException("Endpoint ต้องขึ้นต้นด้วย http:// หรือ https://")
        }
        val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            adapter.configureConnection(this, memberKey)
        }
        try {
            val payload = adapter.buildRequest(
                modelName,
                "คุณคือ $name ทำหน้าที่: $role ตอบเป็นภาษาไทย กระชับและมีเหตุผล",
                prior,
                userPrompt
            )
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${response.take(500)}")
            return adapter.extractText(response)
        } finally {
            conn.disconnect()
        }
    }

    override fun onResume() {
        super.onResume()
        startBridgePolling()
    }

    override fun onPause() {
        stopBridgePolling()
        super.onPause()
    }

    private fun startBridgePolling() {
        if (bridgePollingTask != null) return
        bridgePollingTask = bridgeScheduler.scheduleAtFixedRate({
            val base = prefs.getString("bridge_url", "")?.trim()?.trimEnd('/').orEmpty()
            val token = readApiKey("bridge_token")
            if (base.isBlank() || token.isBlank()) return@scheduleAtFixedRate
            try {
                val poll = (URL("$base/bridge/poll").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/json")
                }
                val payload = try {
                    if (poll.responseCode !in 200..299) throw IllegalStateException("Bridge HTTP ${poll.responseCode}")
                    poll.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
                } finally { poll.disconnect() }
                val message = payload.optJSONObject("message") ?: return@scheduleAtFixedRate
                val id = message.optString("id")
                val body = message.optString("text")
                if (id.isBlank() || body.isBlank()) return@scheduleAtFixedRate
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) addMessage("ChatGPT → AI COUNCIL", body)
                }
                val ack = (URL("$base/bridge/ack").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5000
                    readTimeout = 5000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json")
                }
                try {
                    ack.outputStream.use { it.write(JSONObject().put("id", id).toString().toByteArray(Charsets.UTF_8)) }
                    ack.responseCode
                } finally { ack.disconnect() }
            } catch (_: Exception) {
                // Retry on the next polling interval; never expose bridge credentials in the transcript.
            }
        }, 0, 3, TimeUnit.SECONDS)
    }

    private fun stopBridgePolling() {
        bridgePollingTask?.cancel(false)
        bridgePollingTask = null
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
        bridgeScheduler.shutdownNow()
    }

    private fun LinearParams(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
}