package app.melodia.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.melodia.ui.components.CursorLayout
import app.melodia.ui.theme.LocalIsTv

/**
 * Обычный вход в Яндекс: открывается страница oauth.yandex.ru, где пользователь вводит
 * логин/пароль, подтверждает вход в приложении Яндекса или сканирует QR-код.
 * Приложение не видит и не трогает пароль — оно лишь забирает выданный Яндексом токен
 * из адреса перенаправления (#access_token=...).
 *
 * На ТВ поверх страницы работает курсор, управляемый стрелками пульта (см. [CursorLayout]).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YandexWebLogin(clientId: String, onToken: (String) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    val tv = LocalIsTv.current
    val authUrl = "https://oauth.yandex.ru/authorize?response_type=token&client_id=$clientId"

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val web = try {
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        webViewClient = TokenCatcher(onToken)
                        loadUrl(authUrl)
                    }
                } catch (e: Exception) {
                    // На некоторых ТВ-приставках нет системного WebView
                    TextView(ctx).apply {
                        gravity = Gravity.CENTER
                        textSize = 18f
                        text = "На устройстве не найден Android System WebView.\n" +
                            "Установите его из Google Play и попробуйте снова."
                    }
                }
                CursorLayout(ctx).apply {
                    cursorEnabled = tv && web is WebView
                    addView(web, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    post { requestFocus() }
                }
            },
        )
        if (tv) {
            Text(
                "Стрелки — курсор · OK — нажать · Назад — отмена",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

private class TokenCatcher(private val onToken: (String) -> Unit) : WebViewClient() {
    private var done = false

    private fun check(view: WebView, url: String?): Boolean {
        val token = url?.let { Regex("[#&?]access_token=([^&]+)").find(it)?.groupValues?.get(1) } ?: return false
        if (!done) {
            done = true
            view.stopLoading()
            onToken(token)
        }
        return true
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
        check(view, request.url.toString())

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        if (!check(view, url)) super.onPageStarted(view, url, favicon)
    }
}
