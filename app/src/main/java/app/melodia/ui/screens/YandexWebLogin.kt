package app.melodia.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Обычный вход в Яндекс: открывается страница oauth.yandex.ru, где пользователь вводит
 * логин/пароль, подтверждает вход в приложении Яндекса или сканирует QR-код.
 * Приложение не видит и не трогает пароль — оно лишь забирает выданный Яндексом токен
 * из адреса перенаправления (#access_token=...).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YandexWebLogin(clientId: String, onToken: (String) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    val authUrl = "https://oauth.yandex.ru/authorize?response_type=token&client_id=$clientId"

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            try {
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    isFocusable = true
                    isFocusableInTouchMode = true

                    webViewClient = object : WebViewClient() {
                        private var done = false

                        private fun check(view: WebView, url: String?): Boolean {
                            val token = url?.let(::extractToken) ?: return false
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
                    loadUrl(authUrl)
                    requestFocus()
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
        },
    )
}

private fun extractToken(url: String): String? =
    Regex("[#&?]access_token=([^&]+)").find(url)?.groupValues?.get(1)
