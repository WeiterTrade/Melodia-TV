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

    /** Ключ YouTube API: введённый в приложении, иначе — из сборки. */
    var youtubeKey: String?
        get() = prefs.getString(KEY_YT, null)?.ifBlank { null } ?: app.melodia.BuildConfig.YOUTUBE_API_KEY.ifBlank { null }
        set(value) {
            prefs.edit().apply { if (value.isNullOrBlank()) remove(KEY_YT) else putString(KEY_YT, value.trim()) }.apply()
        }

    private companion object {
        const val KEY_YT = "youtube_key"
        const val KEY_YANDEX = "yandex_token"
    }
}
