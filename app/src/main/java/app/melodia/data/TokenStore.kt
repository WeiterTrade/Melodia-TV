package app.melodia.data

import android.content.Context

/** Хранит OAuth-токен в приватных настройках приложения (доступны только этому приложению). */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    var yandexToken: String?
        get() = prefs.getString(KEY_YANDEX, null)
        set(value) {
            prefs.edit().apply { if (value == null) remove(KEY_YANDEX) else putString(KEY_YANDEX, value) }.apply()
        }

    private companion object {
        const val KEY_YANDEX = "yandex_token"
    }
}
