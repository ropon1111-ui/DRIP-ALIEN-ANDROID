package com.drip.alien

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.widget.*
import android.text.InputType
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val bg = Color.rgb(10, 8, 18)
    private val panel = Color.rgb(22, 17, 34)
    private val purple = Color.rgb(205, 0, 255)
    private val white = Color.WHITE
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = SecureTokenStore(this).read()
        if (!token.isNullOrBlank()) verifyExistingSession(token) else showLogin()
    }

    private fun background() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(16, 8, 28), bg)
    )
    private fun root() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(24, 28, 24, 24)
        background = background()
    }
    private fun label(text: String, size: Float, color: Int = white) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private fun field(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.rgb(150, 140, 165))
        setTextColor(white)
        inputType = type
        setSingleLine(true)
        setPadding(18, 12, 18, 12)
        background = rounded(panel, 18, Color.rgb(65, 45, 82), 1)
    }
    private fun rounded(color: Int, radius: Int, stroke: Int = purple, width: Int = 2) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            setStroke(width, stroke)
        }
    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        setTextColor(white)
        background = rounded(purple, 22, purple, 1)
        isAllCaps = false
        textSize = 16f
        setOnClickListener { action() }
    }
    private fun setStatus(message: String) { status.text = message }

    private fun showLogin(message: String = "Sign in with an account created by the administrator.") {
        val page = root()
        page.addView(label("👽", 44f), LinearLayout.LayoutParams(-1, 62))
        page.addView(label("DRIP ALIEN", 30f, purple), LinearLayout.LayoutParams(-1, 48))
        page.addView(label("GAMING COMPANION", 12f, Color.LTGRAY), LinearLayout.LayoutParams(-1, 30))
        val email = field("EMAIL ADDRESS", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = field("PASSWORD", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        page.addView(email, LinearLayout.LayoutParams(-1, 56).apply { topMargin = 30 })
        page.addView(password, LinearLayout.LayoutParams(-1, 56).apply { topMargin = 14 })
        status = label(message, 12f, Color.LTGRAY)
        page.addView(status, LinearLayout.LayoutParams(-1, 58))
        page.addView(actionButton("LOGIN") {
            val e = email.text.toString().trim()
            val p = password.text.toString()
            if (!Patterns.EMAIL_ADDRESS.matcher(e).matches()) setStatus("Enter a valid email address.")
            else if (p.isBlank()) setStatus("Enter your password.")
            else login(e, p)
        }, LinearLayout.LayoutParams(-1, 56).apply { topMargin = 8 })
        page.addView(label("ACCOUNT ACCESS IS PROVIDED BY ADMIN ONLY", 10f, Color.rgb(174, 150, 190)),
            LinearLayout.LayoutParams(-1, 54))
        setContentView(page)
    }

    private fun login(email: String, password: String) {
        setStatus("Connecting securely…")
        request(BuildConfig.AUTH_API_URL, "POST", null,
            JSONObject().put("email", email).put("password", password)) { code, body ->
            if (code in 200..299 && body.optBoolean("authenticated")) {
                val token = body.optString("token")
                if (token.isBlank()) { runOnUiThread { setStatus("Server did not return a session token.") }; return@request }
                SecureTokenStore(this).write(token)
                runOnUiThread { showDashboard(email) }
            } else runOnUiThread { setStatus("Login failed. Check email/password or account status.") }
        }
    }

    private fun verifyExistingSession(token: String) {
        request(BuildConfig.ME_API_URL, "GET", token, null) { code, body ->
            if (code in 200..299 && body.optBoolean("authenticated")) {
                val email = body.optJSONObject("user")?.optString("email") ?: "Signed-in user"
                runOnUiThread { showDashboard(email) }
            } else {
                SecureTokenStore(this).clear()
                runOnUiThread { showLogin("Session expired. Please sign in again.") }
            }
        }
    }

    private fun request(endpoint: String, method: String, token: String?, payload: JSONObject?, done: (Int, JSONObject) -> Unit) {
        if (endpoint.contains("YOUR-DOMAIN")) {
            runOnUiThread { if (::status.isInitialized) setStatus("Set your HTTPS server URL before login.") else showLogin("Set your HTTPS server URL before login.") }
            return
        }
        thread {
            var code = 0
            val result = try {
                val c = URL(endpoint).openConnection() as HttpURLConnection
                c.requestMethod = method
                c.connectTimeout = 12000
                c.readTimeout = 12000
                c.setRequestProperty("Accept", "application/json")
                if (payload != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                }
                if (!token.isNullOrBlank()) c.setRequestProperty("Authorization", "Bearer $token")
                code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                c.disconnect()
                JSONObject(raw)
            } catch (_: Exception) { JSONObject() }
            done(code, result)
        }
    }

    private fun showDashboard(email: String) {
        val page = root()
        page.addView(label("👽", 42f), LinearLayout.LayoutParams(-1, 54))
        page.addView(label("DRIP ALIEN", 28f, purple), LinearLayout.LayoutParams(-1, 48))
        page.addView(label("WELCOME", 13f, Color.LTGRAY), LinearLayout.LayoutParams(-1, 32))
        page.addView(label(email, 13f, white), LinearLayout.LayoutParams(-1, 38))
        page.addView(infoCard("SENSITIVITY GUIDE", "Learn how to tune in-game sensitivity using the game's own settings."))
        page.addView(infoCard("HUD GUIDE", "Tips for arranging your own on-screen controls."))
        page.addView(infoCard("DEVICE GUIDE", "Android companion interface designed with vivo Y19s Pro in mind."))
        page.addView(actionButton("LOG OUT") { logout() },
            LinearLayout.LayoutParams(-1, 56).apply { topMargin = 22 })
        setContentView(page)
    }

    private fun infoCard(heading: String, body: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            background = rounded(panel, 18, Color.rgb(91, 34, 120), 1)
        }
        box.addView(label(heading, 15f, purple))
        box.addView(TextView(this).apply {
            text = body
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(4, 10, 4, 4)
        })
        box.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 13 }
        return box
    }

    private fun logout() {
        val token = SecureTokenStore(this).read()
        SecureTokenStore(this).clear()
        if (!token.isNullOrBlank()) {
            request(BuildConfig.LOGOUT_API_URL, "POST", token, JSONObject()) { _, _ ->
                runOnUiThread { showLogin("You have been logged out.") }
            }
        } else showLogin()
    }
}

private class SecureTokenStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("drip_alien_secure", Context.MODE_PRIVATE)
    private val alias = "drip_alien_session_key"

    private fun key(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build())
        return generator.generateKey()
    }
    fun write(value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("token", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }
    fun read(): String? = try {
        val iv = Base64.decode(prefs.getString("iv", null), Base64.NO_WRAP)
        val data = Base64.decode(prefs.getString("token", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(data), Charsets.UTF_8)
    } catch (_: Exception) { null }
    fun clear() { prefs.edit().clear().apply() }
}
