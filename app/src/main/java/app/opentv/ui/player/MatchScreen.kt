/*
 * MM IPTV. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.ui.player

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import app.opentv.core.AppSettings
import app.opentv.player.PlayerController
import app.opentv.player.ScreenMode
import app.opentv.player.bestScreenMode
import app.opentv.core.findActivity
import kotlin.math.roundToInt

private const val TAG = "MMPantalla"
/** Por debajo de esto los menús se ven a saltos: al salir del video se devuelve la pantalla a lo suyo. */
private const val SMOOTH_MENUS_HZ = 48f

@Suppress("DEPRECATION")
private fun display(context: Context) = context.findActivity()?.windowManager?.defaultDisplay

private fun android.view.Display.Mode.toScreenMode() = ScreenMode(modeId, physicalWidth, physicalHeight, refreshRate)

/** Las velocidades que ofrece la TV en su resolución actual, para mostrarlas en los ajustes. */
internal fun screenRates(context: Context): List<Int> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return emptyList()
    val display = display(context) ?: return emptyList()
    val now = display.mode
    return display.supportedModes
        .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
        .map { it.refreshRate.roundToInt() }.distinct().sorted()
}

/** Pone la TV a la velocidad del video de [controller], si el usuario lo activó y la TV la tiene. */
@Composable
internal fun MatchScreenToVideo(controller: PlayerController) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val context = LocalContext.current
    val enabled by AppSettings.get(context).matchFrameRate.collectAsState()
    val fps by controller.frameRate.collectAsState()
    LaunchedEffect(enabled, fps) {
        if (!enabled || fps <= 0f) return@LaunchedEffect
        val display = display(context) ?: return@LaunchedEffect
        val best = bestScreenMode(fps, display.mode.toScreenMode(), display.supportedModes.map { it.toScreenMode() })
        Log.i(TAG, "Video a $fps, pantalla a ${display.mode.refreshRate}, cambio a ${best?.refreshRate ?: "nada"}")
        if (best != null) setMode(context, best.id)
    }
    DisposableEffect(Unit) {
        onDispose { if ((display(context)?.mode?.refreshRate ?: 60f) < SMOOTH_MENUS_HZ) setMode(context, 0) }
    }
}

private fun setMode(context: Context, id: Int) {
    val window = context.findActivity()?.window ?: return
    if (window.attributes.preferredDisplayModeId == id) return
    window.attributes = window.attributes.apply { preferredDisplayModeId = id }
}
