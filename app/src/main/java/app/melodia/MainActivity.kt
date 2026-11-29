package app.melodia

import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import app.melodia.ui.AppRoot
import app.melodia.ui.MainViewModel
import app.melodia.ui.theme.LocalIsTv
import app.melodia.ui.theme.MelodiaTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = isTvDevice(this)

        // Уведомление с плеером нужно только на телефоне (Android 13+ спрашивает разрешение)
        if (!tv && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        setContent {
            MelodiaTheme(vm.theme.value) {
                CompositionLocalProvider(LocalIsTv provides tv) {
                    AppRoot(vm)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.player.refresh()
        vm.pollGoogleNow() // вернулись со страницы входа Google — сразу проверяем
    }
}

/** Определяет, запущено ли приложение на телевизоре / ТВ-приставке. */
fun isTvDevice(context: Context): Boolean {
    val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}
