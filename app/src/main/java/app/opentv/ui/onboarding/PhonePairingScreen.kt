/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.data.model.Source
import app.opentv.pairing.PairingServer
import app.opentv.pairing.QrCodes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * "Set it up from your phone."
 *
 * Shows a QR code pointing at a web server running on this television, plus a six-digit code
 * the phone must echo back. See [PairingServer] for why it works this way rather than through
 * a website.
 */
@Composable
fun PhonePairingScreen(
    onCheck: (Source, (String?) -> Unit) -> Unit,
    onReceived: (Source) -> Unit,
    onCancel: () -> Unit,
) {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val server = remember { PairingServer(scope) }
    val state by server.state.collectAsState()
    var fallo by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        server.start()
        onDispose {
            // Never leave a socket listening on someone's home network after they have
            // navigated away.
            server.stop()
            scope.cancel()
        }
    }

    LaunchedEffect(state) {
        (state as? PairingServer.State.Received)?.let { recibido ->
            onCheck(recibido.draft) { motivo ->
                if (motivo == null) onReceived(recibido.draft) else fallo = motivo
            }
        }
    }

    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        val motivo = fallo
        if (motivo != null) {
            Aviso(
                titulo = "No se pudo entrar con esos datos",
                texto = "Revisa que estén completos y vuelve a enviarlos desde el celular.\n$motivo",
                onReintentar = { fallo = null; server.start() },
                onCancel = onCancel,
            )
        } else when (val current = state) {
            is PairingServer.State.Listening -> Listening(current.session, onCancel)

            is PairingServer.State.Failed -> Aviso(
                titulo = stringResource(R.string.pairing_stopped),
                texto = current.reason,
                onReintentar = { server.start() },
                onCancel = onCancel,
            )

            is PairingServer.State.Received -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.pairing_got_it))
            }

            PairingServer.State.Idle -> CircularProgressIndicator()
        }
    }
}

@Composable
private fun Aviso(titulo: String, texto: String, onReintentar: () -> Unit, onCancel: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 640.dp)) {
        Text(titulo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onReintentar) { Text(stringResource(R.string.common_try_again)) }
            OutlinedButton(onClick = onCancel) { Text("Escribirla con el control") }
        }
    }
}

@Composable
private fun Listening(session: PairingServer.Session, onCancel: () -> Unit) {
    // Generated once per session rather than on every recomposition — encoding is not free
    // and the content does not change.
    val qr = remember(session.url) { QrCodes.render(session.url, QR_SIZE_PX) }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val lado = minOf(maxHeight, maxWidth * 0.4f, 380.dp)
        val ladoAngosto = minOf(maxWidth, 280.dp)
        if (maxWidth >= 700.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(44.dp),
            ) {
                if (qr != null) Codigo(qr, lado)
                Pasos(session, onCancel, Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (qr != null) Codigo(qr, ladoAngosto)
                Pasos(session, onCancel, Modifier)
            }
        }
    }
}

@Composable
private fun Codigo(qr: android.graphics.Bitmap, lado: androidx.compose.ui.unit.Dp) {
    Image(
        bitmap = qr.asImageBitmap(),
        contentDescription = stringResource(R.string.pairing_qr_desc),
        modifier = Modifier
            .size(lado)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(12.dp),
    )
}

@Composable
private fun Pasos(session: PairingServer.Session, onCancel: () -> Unit, modifier: Modifier) {
    val gris = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Text("Agrega tu lista con tu celular", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(14.dp))
        listOf(
            "1. Conecta el celular al mismo wifi de la TV.",
            "2. Apunta la cámara al código y abre el enlace.",
            "3. Escribe este número y pega tu lista:",
        ).forEach {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = gris)
            Spacer(Modifier.height(4.dp))
        }
        Text(
            // Separado en dos grupos: se lee de lejos y se escribe en el celular.
            text = session.confirmCode.chunked(3).joinToString(" "),
            fontSize = 48.sp,
            lineHeight = 56.sp,
            style = MaterialTheme.typography.displaySmall,
        )
        Spacer(Modifier.height(10.dp))
        Text("¿No lee el código? Escribe en el navegador del celular:", style = MaterialTheme.typography.bodyMedium, color = gris)
        Text("http://${session.shortUrl}", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(20.dp))
        val context = LocalContext.current
        val settings = remember { AppSettings.get(context) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel) { Text("Escribirla con el control") }
            // El equipo puede creer que es una TV sin serlo: esto lo corrige y abre el formulario.
            TextButton(onClick = { settings.setAppMode(AppSettings.AppMode.PHONE) }) { Text("Estoy en un celular") }
        }
    }
}

private const val QR_SIZE_PX = 600
