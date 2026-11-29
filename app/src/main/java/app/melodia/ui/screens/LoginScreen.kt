package app.melodia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.melodia.BuildConfig
import app.melodia.ui.LoginState
import app.melodia.ui.MainViewModel

@Composable
fun LoginScreen(vm: MainViewModel) {
    var showWeb by rememberSaveable { mutableStateOf(false) }
    if (showWeb) {
        YandexWebLogin(
            clientId = BuildConfig.YANDEX_CLIENT_ID,
            onToken = { token -> showWeb = false; vm.saveToken(token) },
            onCancel = { showWeb = false },
        )
        return
    }

    val state by vm.login
    var showOther by rememberSaveable { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(state) { runCatching { firstFocus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text("ArMusic", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text("Войдите в Яндекс Музыку", style = MaterialTheme.typography.titleLarge)

        when (val s = state) {
            is LoginState.WaitingForUser -> {
                Text(
                    "На телефоне откройте ${s.code.verificationUrl.removePrefix("https://")}\nи введите код:",
                    textAlign = TextAlign.Center,
                )
                Text(s.code.userCode, fontSize = 56.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp)
                CircularProgressIndicator()
                OutlinedButton(onClick = { vm.login.value = LoginState.Idle }, Modifier.focusRequester(firstFocus)) {
                    Text("Отмена")
                }
            }
            LoginState.Requesting -> CircularProgressIndicator()
            else -> {
                if (s is LoginState.Error) Text(s.message, color = MaterialTheme.colorScheme.error)

                Button(onClick = { showWeb = true }, Modifier.focusRequester(firstFocus)) {
                    Text("Войти через Яндекс")
                }
                Text(
                    "Откроется страница входа Яндекса: логин и пароль, Яндекс ID или QR-код с телефона.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 520.dp),
                )

                if (vm.deviceLoginAvailable) {
                    OutlinedButton(onClick = vm::startDeviceLogin) { Text("Войти по коду с телефона") }
                }

                TextButton(onClick = { showOther = !showOther }) {
                    Text(if (showOther) "Скрыть" else "Другие способы")
                }
                if (showOther) {
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("OAuth-токен") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.saveToken(token) }),
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    )
                    OutlinedButton(onClick = { vm.saveToken(token) }, enabled = token.isNotBlank()) {
                        Text("Сохранить токен")
                    }
                }
            }
        }
    }
}
