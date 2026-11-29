package com.ivandyshliuk.depotflow.mobile

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val buttons = mutableListOf<Button>()
    private lateinit var status: TextView
    private var endpoint = ""
    private var accessToken: String? = null
    private var refreshToken: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 64, 32, 32)
        }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        root.addView(TextView(this).apply { text = "DepotFlow · Warehouse"; textSize = 28f })
        val url = root.input("Server URL").apply {
            if (BuildConfig.DEBUG) setText("http://10.0.2.2:18080")
        }
        val user = root.input("Username")
        val password = root.input("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        root.button("Sign in") {
            val server = url.text.toString().trim().trimEnd('/')
            val username = user.text.toString().trim()
            val secret = password.text.toString()
            run {
                val uri = URI(server)
                val local = BuildConfig.DEBUG && uri.scheme == "http" && uri.host in setOf("10.0.2.2", "127.0.0.1")
                require(uri.host != null && (uri.scheme == "https" || local) && uri.userInfo == null &&
                        uri.rawQuery == null && uri.rawFragment == null && uri.rawPath.isNullOrEmpty()) {
                    "Enter an HTTPS server URL or the debug emulator address."
                }
                endpoint = server
                clearSession()
                updateSession(request("/api/auth/login", JSONObject().put("username", username).put("password", secret)))
                runOnUiThread { password.text.clear() }
                "Signed in as $username."
            }
        }
        val item = root.input("Stock item ID", InputType.TYPE_CLASS_NUMBER)
        val quantity = root.input("Quantity", InputType.TYPE_CLASS_NUMBER)
        root.button("Read stock") {
            val id = item.text.toString().toLongOrNull()
            run { renderItem(request("/api/stock-items/${positive(id, "stock item ID")}")) }
        }
        root.button("Receive stock") {
            val id = item.text.toString().toLongOrNull()
            val count = quantity.text.toString().toIntOrNull()
            run {
                require(count != null && count > 0) { "Enter a positive quantity." }
                renderItem(request("/api/stock-items/${positive(id, "stock item ID")}/receive",
                    JSONObject().put("quantity", count), UUID.randomUUID().toString()))
            }
        }
        root.button("Sign out") {
            run {
                try {
                    refreshToken?.let { request("/api/auth/logout", JSONObject().put("refreshToken", it)) }
                } finally { clearSession() }
                "Signed out."
            }
        }
        status = TextView(this).apply {
            textSize = 17f
            text = "Sign in to read or receive stock."
            accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(status)
    }

    private fun request(path: String, body: JSONObject? = null, key: String? = null, retry: Boolean = true): JSONObject {
        val auth = path.startsWith("/api/auth/")
        if (!auth) requireNotNull(accessToken) { "Sign in first." }
        val connection = URI(endpoint + path).toURL().openConnection() as HttpURLConnection
        var code: Int
        val raw: String
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = if (body == null) "GET" else "POST"
            if (!auth) accessToken?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            key?.let { connection.setRequestProperty("Idempotency-Key", it) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally { connection.disconnect() }
        if (code == 401 && retry && !auth && refreshToken != null) {
            val token = refreshToken
            try { updateSession(request("/api/auth/refresh", JSONObject().put("refreshToken", token), retry = false)) }
            catch (failure: Exception) { clearSession(); throw IllegalStateException("Session expired. Sign in again.", failure) }
            return request(path, body, key, false)
        }
        val parsed = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
        check(code in 200..299) { parsed.optString("message", "Server returned HTTP $code") }
        return parsed
    }

    private fun updateSession(tokens: JSONObject) {
        accessToken = tokens.getString("accessToken")
        refreshToken = tokens.getString("refreshToken")
    }

    private fun clearSession() { accessToken = null; refreshToken = null }

    private fun positive(value: Long?, field: String): Long {
        require(value != null && value > 0) { "Enter a valid $field." }
        return value
    }

    private fun renderItem(item: JSONObject): String =
        "Position #${item.getLong("id")} · ${item.getJSONObject("product").getString("name")}\n" +
        "On hand: ${item.getInt("onHand")} · Reserved: ${item.getInt("reserved")} · Available: ${item.getInt("available")}"

    private fun run(action: () -> String) {
        buttons.forEach { it.isEnabled = false }
        status.text = "Working…"
        executor.execute {
            val message = try { action() } catch (error: Exception) { error.message ?: "Request failed." }
            runOnUiThread {
                if (!isDestroyed) {
                    status.text = message
                    buttons.forEach { it.isEnabled = true }
                }
            }
        }
    }

    private fun LinearLayout.input(hintText: String, kind: Int = InputType.TYPE_CLASS_TEXT): EditText =
        EditText(this@MainActivity).apply {
            hint = hintText
            inputType = kind
            setSingleLine()
            addView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

    private fun LinearLayout.button(title: String, click: () -> Unit) {
        val button = Button(this@MainActivity).apply { text = title; setOnClickListener { click() } }
        buttons.add(button)
        addView(button)
    }

    override fun onDestroy() { executor.shutdownNow(); super.onDestroy() }
}
