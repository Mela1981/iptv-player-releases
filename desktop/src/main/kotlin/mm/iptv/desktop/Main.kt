/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() {
    // Menús y diálogos en ventanas propias: así se ven encima del video de VLC.
    System.setProperty("compose.layers.type", "WINDOW")
    Licencia.evaluar()
    application {
        val state = remember { AppState() }
        val windowState = rememberWindowState(placement = WindowPlacement.Maximized, size = DpSize(1366.dp, 768.dp))
        LaunchedEffect(Unit) { state.start() }
        LaunchedEffect(Unit) { while (true) { Licencia.evaluar(); kotlinx.coroutines.delay(60_000L) } }
        // Al salir de pantalla completa, la ventana vuelve a como estaba
        var antes by remember { androidx.compose.runtime.mutableStateOf(WindowPlacement.Maximized) }
        LaunchedEffect(state.fullscreen) {
            if (state.fullscreen) {
                antes = windowState.placement
                // Windows no tapa la barra de tareas si se pasa directo desde una ventana maximizada
                if (antes == WindowPlacement.Maximized) { windowState.placement = WindowPlacement.Floating; kotlinx.coroutines.delay(120) }
                windowState.placement = WindowPlacement.Fullscreen
            }
            else if (windowState.placement == WindowPlacement.Fullscreen) windowState.placement = antes
        }
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "MM IPTV",
            icon = painterResource("mm.png"),
            // "Preview": si no, las flechas se van a mover el foco entre botones y no cambian de canal
            onPreviewKeyEvent = { e ->
                val handler = PlayerKeys.handler
                if (handler == null && e.type == KeyEventType.KeyDown && e.key == Key.Escape && state.ficha != null) {
                    state.ficha = null
                    true
                } else if (handler == null || e.type != KeyEventType.KeyDown) {
                    false
                } else {
                    val k = when (e.key) {
                        Key.DirectionUp, Key.PageUp -> PlayerKey.UP
                        Key.DirectionDown, Key.PageDown -> PlayerKey.DOWN
                        Key.DirectionLeft -> PlayerKey.LEFT
                        Key.DirectionRight -> PlayerKey.RIGHT
                        Key.Spacebar -> PlayerKey.SPACE
                        Key.Escape -> PlayerKey.ESC
                        Key.F, Key.F11 -> PlayerKey.FULLSCREEN
                        Key.M -> PlayerKey.MUTE
                        Key.L -> PlayerKey.LIST
                        else -> null
                    }
                    if (k == null || (PlayerKeys.escribiendo && k != PlayerKey.ESC)) false
                    else { handler(k); true }
                }
            },
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = java.awt.Dimension(1000, 640)
                barraOscura(window)
            }
            MmTheme {
                val playing = state.playing
                val scale = state.settingsVersion.let { Config.int("uiScale", 100) } / 100f
                val base = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density * scale, base.fontScale),
                ) {
                when {
                    // Pide la licencia sin cortar lo que se está viendo
                    Licencia.bloqueada && playing == null -> Box(
                        Modifier.fillMaxSize().background(Brand.Black).padding(top = 24.dp),
                    ) { LicenciaPage(pedir = true) }
                    !state.hasSources -> LoginScreen(state)
                    state.showProfilePicker -> ProfilePicker(state)
                    playing != null -> PlayerScreen(state, playing)
                    else -> MainScreen(state)
                }
                }
                LicenciaAviso { state.playing = null; state.fullscreen = false; state.showProfilePicker = false; state.tab = Tab.SETTINGS; state.abrirLicencia = true }
                state.blockedMessage?.let { msg ->
                    AlertDialog(
                        onDismissRequest = { state.blockedMessage = null },
                        title = { Text("MM IPTV") },
                        text = { Text(msg) },
                        confirmButton = { TextButton(onClick = { state.blockedMessage = null }) { Text("OK") } },
                    )
                }
            }
        }
    }
}

/** Pide a Windows la barra de título oscura, para que no quede una franja blanca sobre la app. */
private fun barraOscura(window: java.awt.Window) {
    if (!System.getProperty("os.name").startsWith("Windows")) return
    runCatching {
        com.sun.jna.NativeLibrary.getInstance("dwmapi").getFunction("DwmSetWindowAttribute")
            .invokeInt(arrayOf(com.sun.jna.Native.getComponentPointer(window), 20, com.sun.jna.ptr.IntByReference(1), 4))
    }
}
