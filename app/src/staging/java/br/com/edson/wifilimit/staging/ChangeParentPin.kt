package br.com.edson.wifilimit.staging

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import br.com.edson.wifilimit.R
import br.com.edson.wifilimit.security.PinPolicy
import br.com.edson.wifilimit.security.PinResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun PinPage(change: ((String, String, String) -> PinResult)?) {
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    val focus = LocalFocusManager.current
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    fun clear() { current = ""; next = ""; repeated = "" }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { clear(); message = "" }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = busy) {}
    val problem = when {
        next.length == PinPolicy.LENGTH && !PinPolicy.acceptableNew(next) -> "Evite sequências e dígitos repetidos."
        next.isNotEmpty() && next == current -> "Escolha um PIN diferente do atual."
        repeated.length == PinPolicy.LENGTH && next != repeated -> "A confirmação não coincide."
        else -> ""
    }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(R.drawable.v1_icon_lock), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(if (change == null) "Entre como responsável com PIN configurado neste aparelho."
            else "Use seis dígitos. A alteração vale só neste aparelho.")
        @Composable fun Field(label: String, tag: String, value: String, update: (String) -> Unit) {
            OutlinedTextField(value, {
                if (it.length <= PinPolicy.LENGTH && it.all { digit -> digit in '0'..'9' }) {
                    update(it)
                    message = ""
                }
            }, Modifier.fillMaxWidth().testTag(tag), enabled = !busy && change != null, singleLine = true,
                label = { Text(label) }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        }
        Field("PIN atual", "pin_current", current) { current = it }
        Field("Novo PIN", "pin_new", next) { next = it }
        Field("Confirme o novo PIN", "pin_repeat", repeated) { repeated = it }
        if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
        if (message.isNotEmpty()) Text(message)
        val ready = change != null && !busy && PinPolicy.validFormat(current) &&
            PinPolicy.acceptableNew(next) && next == repeated && problem.isEmpty()
        FamilyButton(if (busy) "Salvando…" else "Salvar PIN", ready) {
            if (ready && change != null && !busy) {
                val old = current
                val fresh = next
                val check = repeated
                busy = true
                clear()
                focus.clearFocus()
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) { change(old, fresh, check) }
                        message = when (result) {
                            is PinResult.Success -> "PIN alterado neste aparelho."
                            is PinResult.Incorrect -> "PIN atual incorreto. Tentativas restantes: ${result.attemptsLeft}."
                            is PinResult.Locked -> "Aguarde ${result.seconds} s antes de tentar novamente."
                            PinResult.Unavailable -> "Não foi possível confirmar a alteração."
                        }
                    } finally { busy = false }
                }
            }
        }
    }
}
