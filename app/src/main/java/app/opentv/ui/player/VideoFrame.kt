/*
 * MM IPTV — tamaño de la imagen: ajustar, acercar, estirar y quitar el marco negro. GPL-3.0-or-later.
 */
package app.opentv.ui.player

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Formas de mostrar la imagen. Las tres primeras son las de Media3 y dan lo mismo cuando el canal
 * ya viene en el formato de la pantalla; por eso existen las demás, que siempre se notan.
 */
object VideoAspect {
    const val FIT = 0
    const val STRETCH = 3
    const val FILL = 4
    const val AUTO = 90
    const val WIDE = 1609
    const val CLASSIC = 403

    /** Cada modo con su nombre, en el orden del menú. De 101 a 200 es un acercamiento en %. */
    val options: List<Pair<Int, String>> = listOf(
        FIT to "Original",
        AUTO to "Quitar marco negro (automático)",
        FILL to "Llenar la pantalla (recorta)",
        STRETCH to "Estirar a la pantalla",
        105 to "Zoom 105 %",
        110 to "Zoom 110 %",
        115 to "Zoom 115 %",
        125 to "Zoom 125 %",
        133 to "Zoom 133 % (cine)",
        WIDE to "Forzar 16:9",
        CLASSIC to "Forzar 4:3",
    )
}

/** Tamaño de la vista de video y cómo se acomoda la imagen dentro de ella. */
internal data class FrameSize(val width: Float, val height: Float, val resizeMode: Int)

internal fun frameSize(mode: Int, screenWidth: Float, screenHeight: Float, autoZoom: Float): FrameSize {
    fun zoomed(z: Float) = FrameSize(screenWidth * z, screenHeight * z, VideoAspect.FIT)
    fun forced(ratio: Float): FrameSize =
        if (screenWidth / screenHeight > ratio) FrameSize(screenHeight * ratio, screenHeight, VideoAspect.STRETCH)
        else FrameSize(screenWidth, screenWidth / ratio, VideoAspect.STRETCH)
    return when (mode) {
        VideoAspect.AUTO -> zoomed(autoZoom)
        VideoAspect.WIDE -> forced(16f / 9f)
        VideoAspect.CLASSIC -> forced(4f / 3f)
        in 101..200 -> zoomed(mode / 100f)
        VideoAspect.FILL, VideoAspect.STRETCH -> FrameSize(screenWidth, screenHeight, mode)
        else -> FrameSize(screenWidth, screenHeight, VideoAspect.FIT)
    }
}

/**
 * Cuánto se puede acercar un cuadro sin perder imagen: solo cuando hay negro por los cuatro lados.
 * Devuelve null si el cuadro está casi todo negro y no permite decidir.
 */
internal fun borderZoom(pixels: IntArray, width: Int, height: Int): Float? {
    fun lit(x: Int, y: Int): Boolean {
        val p = pixels[y * width + x]
        return maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) > 30
    }
    // Un par de puntos sueltos son ruido de compresión, no imagen
    fun rowLit(y: Int) = (0 until width).count { lit(it, y) } > width / 50
    fun columnLit(x: Int) = (0 until height).count { lit(x, it) } > height / 50
    val top = (0 until height).firstOrNull(::rowLit) ?: return null
    val bottom = height - 1 - (height - 1 downTo 0).first(::rowLit)
    val left = (0 until width).firstOrNull(::columnLit) ?: return null
    val right = width - 1 - (width - 1 downTo 0).first(::columnLit)
    if (top + bottom > height * 0.6f || left + right > width * 0.6f) return null
    val vertical = height / (height - 2f * minOf(top, bottom))
    val horizontal = width / (width - 2f * minOf(left, right))
    return minOf(vertical, horizontal).let { if (it < 1.02f) 1f else it }
}

private suspend fun sampleZoom(surface: SurfaceView): Float? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !surface.holder.surface.isValid) return null
    val bitmap = Bitmap.createBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
    val copied = suspendCancellableCoroutine { next ->
        try {
            PixelCopy.request(surface, bitmap, { next.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
        } catch (e: IllegalArgumentException) {
            next.resume(false)
        }
    }
    if (!copied) return null
    val pixels = IntArray(SAMPLE_WIDTH * SAMPLE_HEIGHT)
    bitmap.getPixels(pixels, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, SAMPLE_HEIGHT)
    return borderZoom(pixels, SAMPLE_WIDTH, SAMPLE_HEIGHT)
}

private const val SAMPLE_WIDTH = 320
private const val SAMPLE_HEIGHT = 180

@OptIn(UnstableApi::class)
@Composable
internal fun VideoFrame(
    player: Player,
    mode: Int,
    contentKey: Any?,
    modifier: Modifier = Modifier,
    onView: (PlayerView) -> Unit = {},
) {
    var view by remember { mutableStateOf<PlayerView?>(null) }
    var autoZoom by remember(contentKey, mode) { mutableFloatStateOf(1f) }

    LaunchedEffect(contentKey, mode, view) {
        if (mode != VideoAspect.AUTO) return@LaunchedEffect
        val surface = view?.videoSurfaceView as? SurfaceView ?: return@LaunchedEffect
        // Manda el cuadro con menos borde de los últimos: una escena oscura no debe recortar nada
        val recent = ArrayDeque<Float>()
        while (true) {
            delay(2_000)
            val zoom = sampleZoom(surface) ?: continue
            recent.addLast(zoom)
            if (recent.size > 4) recent.removeFirst()
            val safe = recent.min()
            if (safe < autoZoom || recent.size >= 3) autoZoom = safe
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val frame = frameSize(mode, maxWidth.value, maxHeight.value, autoZoom)
        AndroidView(
            modifier = Modifier.requiredSize(Dp(frame.width), Dp(frame.height)),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    // Al cambiar de canal queda el último cuadro en vez de un pantallazo negro
                    setKeepContentOnPlayerReset(true)
                    subtitleView?.setUserDefaultStyle()
                    subtitleView?.setUserDefaultTextSize()
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    view = this
                    onView(this)
                }
            },
            update = {
                it.resizeMode = when (frame.resizeMode) {
                    VideoAspect.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    VideoAspect.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                // Con zoom, el borde de abajo queda fuera de pantalla: los subtítulos suben lo mismo
                val hidden = ((1f - maxHeight.value / frame.height) / 2f).coerceAtLeast(0f)
                it.subtitleView?.setBottomPaddingFraction(SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION + hidden)
            },
        )
    }
}
