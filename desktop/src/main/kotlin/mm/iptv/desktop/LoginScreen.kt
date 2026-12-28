/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LoginMode(val label: String) { XTREAM("Xtream Codes"), M3U("Lista M3U") }

@Composable
fun LoginScreen(state: AppState) {
    Box(Modifier.fillMaxSize().background(Brand.Black), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(32.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MmLogo(56.dp)
                Spacer(Modifier.width(14.dp))
                Text("MM IPTV", color = Brand.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(28.dp))
            Column(Modifier.fillMaxWidth().background(Brand.Card, Brand.Shape).padding(24.dp)) {
                SourceForm(existing = null, onDone = { state.addSource(it) }, onCancel = null)
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.VerifiedUser, null, tint = Brand.Green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Conexión segura", color = Brand.Muted)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "ID ${Config.deviceId} · Versión ${Config.version}",
                color = Brand.Muted, fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Formulario para agregar o editar un proveedor: Xtream o M3U. */
@Composable
fun SourceForm(existing: SourceConfig?, onDone: (SourceConfig) -> Unit, onCancel: (() -> Unit)?) {
    var mode by remember {
        mutableStateOf(
            when {
                existing?.type == SourceType.M3U -> LoginMode.M3U
                else -> LoginMode.XTREAM
            },
        )
    }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var server by remember { mutableStateOf(existing?.server ?: "") }
    var user by remember { mutableStateOf(existing?.username ?: "") }
    var pass by remember { mutableStateOf(existing?.password ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
        error = null
        busy = true
        scope.launch {
            try {
                when (mode) {
                    LoginMode.XTREAM -> {
                        val base = existing ?: SourceConfig(SourceType.XTREAM, "")
                        val src = base.copy(type = SourceType.XTREAM, server = server.trim(), username = user.trim(), password = pass.trim(), name = name.trim())
                        withContext(Dispatchers.IO) { Catalog(src).account() }
                        onDone(src)
                    }
                    LoginMode.M3U -> {
                        val base = existing ?: SourceConfig(SourceType.M3U, "")
                        val src = base.copy(type = SourceType.M3U, server = server.trim(), username = "", password = "", name = name.trim())
                        val n = withContext(Dispatchers.IO) { Catalog(src).liveChannels().size }
                        if (n == 0) error = "La lista no tiene canales." else onDone(src)
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "No se pudo conectar."
            } finally {
                busy = false
            }
        }
    }

    /** Al pegar el enlace o el mensaje del proveedor, los datos se reparten solos. */
    fun alEscribir(nuevo: String) {
        val d = if (nuevo.length > server.length + 5) PegarLista.leer(nuevo) else null
        if (d != null && d.tipo == PegarLista.Tipo.XTREAM) {
            mode = LoginMode.XTREAM
            server = d.url
            user = d.usuario
            pass = d.clave
        } else {
            server = nuevo
        }
    }

    val canSubmit = !busy && when (mode) {
        LoginMode.XTREAM -> server.isNotBlank() && user.isNotBlank() && pass.isNotBlank()
        LoginMode.M3U -> server.startsWith("http")
    }

    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LoginMode.entries.forEach { m ->
                val on = m == mode
                Text(
                    m.label,
                    color = if (on) Color.White else Brand.Muted,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .background(if (on) Brand.Red else Brand.CardHi, Brand.Small)
                        .clickable { mode = m; error = null }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        when (mode) {
            LoginMode.XTREAM -> {
                Field(server, ::alEscribir, "Servidor, o pega aquí el enlace completo")
                Spacer(Modifier.height(10.dp))
                Field(user, { user = it }, "Usuario")
                Spacer(Modifier.height(10.dp))
                Field(pass, { pass = it }, "Contraseña", password = true, onDone = { if (canSubmit) submit() })
            }
            LoginMode.M3U -> {
                Field(server, ::alEscribir, "Dirección de la lista (http://…/lista.m3u)", onDone = { if (canSubmit) submit() })
            }
        }
        Spacer(Modifier.height(10.dp))
        Field(name, { name = it.take(30) }, "Nombre para mostrar (opcional)")
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Color(0xFFFF8A80))
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = ::submit,
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Red),
                modifier = Modifier.weight(1f).height(50.dp),
            ) {
                if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                else Text(if (existing != null) "Guardar" else "Entrar", fontSize = 16.sp)
            }
            if (onCancel != null) androidx.compose.material3.TextButton(onClick = onCancel, modifier = Modifier.height(50.dp)) { Text("Cancelar", color = Brand.Muted) }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, password: Boolean = false, onDone: () -> Unit = {}) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, focusedLabelColor = Brand.Red, cursorColor = Brand.Red),
        modifier = Modifier.fillMaxWidth(),
    )
}
