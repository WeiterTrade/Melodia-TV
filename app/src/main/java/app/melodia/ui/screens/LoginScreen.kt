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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.melodia.ui.LoginState
import app.melodia.ui.MainViewModel

@Composable
fun LoginScreen(vm: MainViewModel) {
    val state by vm.login
    var token by remember { mutableStateOf("") }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text("Melodia", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text("Подключите аккаунт Яндекс Музыки", style = MaterialTheme.typography.titleLarge)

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

                if (vm.deviceLoginAvailable) {
                    Button(onClick = vm::startDeviceLogin, Modifier.focusRequester(firstFocus)) {
                        Text("Войти по коду с телефона")
                    }
                    Text("или вставьте OAuth-токен", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(
                        "Вход по коду не настроен в этой сборке (см. README).\nВставьте OAuth-токен вашего аккаунта:",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val fieldModifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("OAuth-токен") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { vm.saveToken(token) }),
                    modifier = if (vm.deviceLoginAvailable) fieldModifier else fieldModifier.focusRequester(firstFocus),
                )
                OutlinedButton(onClick = { vm.saveToken(token) }, enabled = token.isNotBlank()) {
                    Text("Сохранить токен")
                }
            }
        }
    }
}
