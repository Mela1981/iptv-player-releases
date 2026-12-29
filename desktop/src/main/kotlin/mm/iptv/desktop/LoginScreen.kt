/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
    BoxWithConstraints(Modifier.fillMaxSize().background(Brand.Black)) {
        val ancho = maxWidth >= 1000.dp
        Row(Modifier.fillMaxSize()) {
            if (ancho) Box(Modifier.weight(1f).fillMaxHeight().background(Brush.radialGradient(listOf(Color(0xFF5A0B08), Color(0xFF1B0807), Brand.Black)))) {
                Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 72.dp)) {
                    Box(Modifier.offset(x = (-20).dp)) { MmLogo(120.dp, fondo = false) }
                    Spacer(Modifier.height(18.dp))
                    Text("Tu TV,\ntambién en el PC", color = Color.White, fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    Text("Agrega tu propia lista y mira tus canales, películas y series con la misma experiencia de tu TV Box.", color = Color(0xFFD5D7DD), fontSize = 16.sp, lineHeight = 24.sp, modifier = Modifier.widthIn(max = 440.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(32.dp)) {
                    if (!ancho) { MmLogo(72.dp, fondo = false); Spacer(Modifier.height(8.dp)) }
                    Text("Agrega tu lista", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Pega el enlace o el mensaje de tu proveedor en la primera casilla: los datos se llenan solos.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp))
                    SourceForm(existing = null, onDone = { state.addSource(it) }, onCancel = null)
                    Text("MM IPTV no incluye canales. ID ${Config.deviceId}, versión ${Config.version}", color = Color(0xFF7C808B), fontSize = 12.sp, modifier = Modifier.padding(top = 22.dp))
                }
            }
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
