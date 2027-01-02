/*
 * MM IPTV. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.player

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Mide a cuántos cuadros por segundo viene un video.
 *
 * Los canales casi nunca lo declaran, así que se mira el tiempo de los propios cuadros. Hace falta un
 * par de segundos parejos: con menos no se distingue 23,976 de 24, y un salto de la señal daría cualquier cosa.
 */
class FrameRateMeter {
    private val times = LongArray(FRAMES)
    private var count = 0

    /** Devuelve la medida al juntar los cuadros necesarios; null mientras tanto. */
    fun add(timeUs: Long): Float? {
        if (count > 0) {
            val step = timeUs - times[count - 1]
            val first = if (count > 1) times[1] - times[0] else step
            if (step <= 0 || abs(step - first) > first * 0.3) count = 0
        }
        times[count++] = timeUs
        if (count < FRAMES) return null
        val fps = (FRAMES - 1) * 1_000_000f / (times[FRAMES - 1] - times[0])
        count = 0
        return STANDARD.minBy { abs(it - fps) }.takeIf { abs(it - fps) / it < 0.004f }
    }

    fun reset() { count = 0 }

    private companion object {
        const val FRAMES = 61
        val STANDARD = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 50f, 59.94f, 60f)
    }
}

/** Una forma de trabajar de la pantalla: resolución y veces por segundo que se refresca. */
data class ScreenMode(val id: Int, val width: Int, val height: Int, val refreshRate: Float)

/**
 * El modo que muestra [fps] sin repetir cuadros disparejos, en la misma resolución que [current].
 * Devuelve null si ya está bien o si la pantalla no tiene uno mejor.
 */
fun bestScreenMode(fps: Float, current: ScreenMode, modes: List<ScreenMode>): ScreenMode? {
    fun error(mode: ScreenMode): Float {
        val times = (mode.refreshRate / fps).roundToInt().coerceAtLeast(1)
        return abs(mode.refreshRate - fps * times) / mode.refreshRate
    }
    if (fps <= 0f || error(current) < EVEN) return null
    return modes
        .filter { it.width == current.width && it.height == current.height && it.refreshRate >= fps * 0.99f && error(it) < EVEN }
        // Entre los que calzan, el más rápido: los menús también se mueven mejor
        .maxByOrNull { it.refreshRate - error(it) * 100 }
}

/** 60 Hz con 59,94 también se ve parejo: la diferencia es un cuadro cada 16 segundos. */
private const val EVEN = 0.002f
