/*
 * MM IPTV — pantalla de la licencia. GPL-3.0-or-later.
 */
package app.opentv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.opentv.licencia.Licencia
import app.opentv.licencia.LicenciaRules
import app.opentv.ui.RemoteTextField
import kotlinx.coroutines.launch

/** Con [onBack] nulo es la pantalla que pide la licencia: no hay a dónde volver hasta activar un código. */
@Composable
fun LicenciaScreen(onBack: (() -> Unit)?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guardada by Licencia.guardada.collectAsState()
    val completa by Licencia.completa.collectAsState()
    var codigo by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Licencia", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            if (onBack != null) OutlinedButton(onClick = onBack) { Text("Listo") }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.widthIn(max = 760.dp)) {
            Text(
                LicenciaRules.describir(guardada, System.currentTimeMillis(), Licencia.gratisRestante(context)),
                style = MaterialTheme.typography.titleMedium,
                color = if (completa || guardada == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            )
            if (onBack == null) {
                Spacer(Modifier.height(4.dp))
                Text("Tus listas siguen guardadas. Pide el código a quien te entregó la app.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            guardada?.let {
                Spacer(Modifier.height(4.dp))
                Text("Código ${LicenciaRules.bonito(it.codigo)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
            RemoteTextField(
                value = codigo,
                onValueChange = { codigo = it.uppercase(); mensaje = null },
                label = { Text(if (guardada == null) "Código de licencia" else "Cambiar por otro código") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
            mensaje?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    enabled = !ocupado && LicenciaRules.normalizar(codigo).length == 12,
                    onClick = {
                        ocupado = true
                        scope.launch {
                            val fallo = Licencia.activar(context, codigo)
                            error = fallo != null
                            mensaje = fallo ?: "Listo. " + (Licencia.guardada.value?.let(LicenciaRules::titulo) ?: "Licencia activada") + "."
                            if (fallo == null) codigo = ""
                            ocupado = false
                        }
                    },
                ) { Text(if (ocupado) "Revisando…" else "Activar") }
                if (guardada != null) OutlinedButton(
                    enabled = !ocupado,
                    onClick = {
                        ocupado = true
                        scope.launch {
                            val ok = Licencia.revisar(context)
                            error = !ok
                            mensaje = if (ok) "Licencia revisada." else "No se pudo revisar. Revisa tu internet."
                            ocupado = false
                        }
                    },
                ) { Text("Volver a revisar") }
            }
            Spacer(Modifier.height(24.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text("Versión gratis, ${LicenciaRules.DIAS_GRATIS} días", style = MaterialTheme.typography.titleMedium)
                    Text("Una lista, canales en vivo, películas, series y búsqueda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Text("Versión de pago, con licencia", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Sin el límite de ${LicenciaRules.DIAS_GRATIS} días. Varias listas, guía en grilla, órdenes por voz, Ahora en Chile, favoritos y perfiles.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "La licencia es solo de la app: no incluye canales, películas ni listas. Al activar se envían el código, " +
                    "un ID de este equipo (${Licencia.equipo(context)}), su modelo y la versión de la app. " +
                    "Para contar los días gratis se envía una huella anónima del equipo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Sobre cualquier pantalla: "esto es parte de la licencia" y los avisos de vencimiento. */
@Composable
fun LicenciaAvisos(onAbrir: () -> Unit) {
    val pedida by Licencia.pedida.collectAsState()
    val aviso by Licencia.aviso.collectAsState()
    val texto = pedida?.let { "$it: esta función es parte de la licencia. La versión gratis no la incluye." }
        ?: aviso ?: return
    AlertDialog(
        onDismissRequest = { Licencia.cerrarAvisos() },
        title = { Text("Licencia de MM IPTV") },
        text = { Text(texto) },
        confirmButton = { TextButton(onClick = { Licencia.cerrarAvisos(); onAbrir() }) { Text("Ver licencia") } },
        dismissButton = { TextButton(onClick = { Licencia.cerrarAvisos() }) { Text("Ahora no") } },
    )
}
