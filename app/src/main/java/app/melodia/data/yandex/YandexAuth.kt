package app.melodia.data.yandex

import app.melodia.data.ApiException
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.UUID

/**
 * Вход по коду (OAuth Device Flow) — удобен на ТВ: на экране показывается короткий код,
 * пользователь вводит его на телефоне на странице Яндекса и подтверждает доступ.
 */
class YandexAuth(
    private val http: OkHttpClient,
    private val clientId: String,
    private val clientSecret: String,
) {
    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUrl: String,
        val intervalSec: Int,
        val expiresInSec: Int,
    )

    val isConfigured: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()

    fun requestCode(): DeviceCode {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("device_id", UUID.randomUUID().toString().replace("-", ""))
            .add("device_name", "ArMusic TV")
            .build()
        val json = call(Request.Builder().url("$OAUTH/device/code").post(body).build())
        return DeviceCode(
            deviceCode = json.getString("device_code"),
            userCode = json.getString("user_code"),
            verificationUrl = json.optString("verification_url", "https://ya.ru/device"),
            intervalSec = json.optInt("interval", 5),
            expiresInSec = json.optInt("expires_in", 300),
        )
    }

    /** Возвращает токен, либо null, если пользователь ещё не подтвердил вход. */
    fun poll(code: DeviceCode): String? {
        val body = FormBody.Builder()
            .add("grant_type", "device_code")
            .add("code", code.deviceCode)
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .build()
        http.newCall(Request.Builder().url("$OAUTH/token").post(body).build()).execute().use { r ->
            val json = JSONObject(r.body?.string().orEmpty().ifBlank { "{}" })
            if (r.isSuccessful) return json.getString("access_token")
            val error = json.optString("error")
            if (error == "authorization_pending" || error == "slow_down") return null
            throw ApiException(r.code, json.optString("error_description", error))
        }
    }

    private fun call(req: Request): JSONObject =
        http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw ApiException(r.code, text.take(300))
            JSONObject(text)
        }

    private companion object {
        const val OAUTH = "https://oauth.yandex.ru"
    }
}
