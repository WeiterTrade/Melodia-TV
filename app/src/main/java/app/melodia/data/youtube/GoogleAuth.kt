package app.melodia.data.youtube

import android.content.Context
import app.melodia.data.ApiException
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Вход через Google для ТВ (OAuth 2.0 for TV and Limited-Input Devices):
 * на экране QR-код и короткий код, пользователь подтверждает вход на телефоне.
 * client_id/secret — один на всё приложение (тип клиента «TVs and Limited Input devices»).
 */
class GoogleAuth(
    context: Context,
    private val http: OkHttpClient,
    private val clientId: String,
    private val clientSecret: String,
) {
    data class DeviceCode(val deviceCode: String, val userCode: String, val verificationUrl: String, val intervalSec: Int, val expiresInSec: Int)

    private val prefs = context.getSharedPreferences("google_auth", Context.MODE_PRIVATE)
    @Volatile private var accessToken: String? = null
    @Volatile private var expiresAt = 0L

    val isConfigured get() = clientId.isNotBlank() && clientSecret.isNotBlank()
    val isSignedIn get() = prefs.getString("refresh", null) != null

    fun requestCode(): DeviceCode {
        val json = post("https://oauth2.googleapis.com/device/code", mapOf("client_id" to clientId, "scope" to SCOPE))
        return DeviceCode(
            deviceCode = json.getString("device_code"),
            userCode = json.getString("user_code"),
            verificationUrl = json.optString("verification_url", "https://www.google.com/device"),
            intervalSec = json.optInt("interval", 5),
            expiresInSec = json.optInt("expires_in", 1800),
        )
    }

    /** true — вход подтверждён; false — пользователь ещё не подтвердил. */
    fun poll(code: DeviceCode): Boolean {
        val body = FormBody.Builder()
            .add("client_id", clientId).add("client_secret", clientSecret)
            .add("device_code", code.deviceCode)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
        http.newCall(Request.Builder().url(TOKEN).post(body).build()).execute().use { r ->
            val json = JSONObject(r.body?.string().orEmpty().ifBlank { "{}" })
            if (r.isSuccessful) { store(json); return true }
            return when (val err = json.optString("error")) {
                "authorization_pending", "slow_down" -> false
                "access_denied" -> throw ApiException(403, "Вход отклонён на телефоне")
                "expired_token" -> throw ApiException(410, "Код истёк, попробуйте ещё раз")
                else -> throw ApiException(r.code, json.optString("error_description", err))
            }
        }
    }

    /** Действующий access token (обновляется сам по refresh token). */
    @Synchronized
    fun token(): String? {
        val refresh = prefs.getString("refresh", null) ?: return null
        if (accessToken != null && System.currentTimeMillis() < expiresAt - 60_000) return accessToken
        val json = post(TOKEN, mapOf(
            "client_id" to clientId, "client_secret" to clientSecret,
            "refresh_token" to refresh, "grant_type" to "refresh_token",
        ))
        store(json)
        return accessToken
    }

    fun signOut() {
        prefs.edit().clear().apply()
        accessToken = null
    }

    private fun store(json: JSONObject) {
        accessToken = json.getString("access_token")
        expiresAt = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000
        json.optString("refresh_token").ifBlank { null }?.let { prefs.edit().putString("refresh", it).apply() }
    }

    private fun post(url: String, form: Map<String, String>): JSONObject {
        val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
        http.newCall(Request.Builder().url(url).post(body).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw ApiException(r.code, "Google: ${text.take(200)}")
            return JSONObject(text)
        }
    }

    private companion object {
        const val TOKEN = "https://oauth2.googleapis.com/token"
        const val SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
    }
}
