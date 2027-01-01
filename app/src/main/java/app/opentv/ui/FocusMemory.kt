/*
 * MM IPTV. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay

/**
 * Recuerda qué tarjeta tenía el control remoto, para que Atrás vuelva a esa misma y no al principio.
 *
 * Navigation guarda el desplazamiento de las listas, pero no el foco: al volver, la pantalla se veía
 * en el mismo lugar y la primera flecha partía desde cualquier parte.
 */
class FocusMemory(key: String?) {
    var key: String? = key
        private set

    /** Se está volviendo: falta devolver el foco a [key]. */
    var pending: Boolean = key != null
        private set

    /** Otra tarjeta puede recibir el foco de paso mientras la pantalla se arma; eso no cuenta. */
    fun focused(newKey: String) {
        if (pending && newKey != key) return
        pending = false
        key = newKey
    }

    fun giveUp() { pending = false }
}

private val LocalFocusMemory = staticCompositionLocalOf<FocusMemory?> { null }

private val FocusMemorySaver = Saver<FocusMemory, String>(
    save = { it.key.orEmpty() },
    restore = { FocusMemory(it.ifEmpty { null }) },
)

private const val GIVE_UP_MILLIS = 2_500L

/** [start]: tarjeta que recibe el foco la primera vez; sin ella, ninguna. */
@Composable
fun rememberFocusMemory(start: String? = null): FocusMemory {
    val memory = rememberSaveable(saver = FocusMemorySaver) { FocusMemory(start) }
    // La tarjeta puede ya no existir (la lista cambió): no robar el foco mucho después
    LaunchedEffect(memory) { if (memory.pending) { delay(GIVE_UP_MILLIS); memory.giveUp() } }
    return memory
}

@Composable
fun WithFocusMemory(memory: FocusMemory = rememberFocusMemory(), content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalFocusMemory provides memory, content = content)

/** Va antes de `clickable`. [key] debe ser única en la pantalla. */
@Composable
fun Modifier.remembersFocus(key: String): Modifier {
    val memory = LocalFocusMemory.current ?: return this
    val requester = remember { FocusRequester() }
    LaunchedEffect(memory, key) {
        // Recién armada puede no estar medida todavía: se intenta unos cuadros
        var tries = 0
        while (memory.pending && memory.key == key && tries++ < 20) {
            runCatching { requester.requestFocus() }
            withFrameNanos { }
        }
    }
    return this.focusRequester(requester).onFocusChanged { if (it.isFocused) memory.focused(key) }
}
