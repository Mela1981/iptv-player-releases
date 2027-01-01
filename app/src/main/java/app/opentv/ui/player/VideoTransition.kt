/*
 * MM IPTV. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.ui.player

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * El paso entre la pantalla completa y lo que hay detrás, sin cortes ni negro.
 *
 * El video vive en una superficie propia que no se puede animar, y al cambiar de pantalla se desmonta
 * y se vuelve a montar. Por eso se toma una foto del último cuadro, se muestra encima de todo y es la
 * foto la que se mueve: tapa el armado de la otra pantalla hasta que el video de verdad aparece debajo.
 */
internal object VideoTransition {
    enum class Kind { TO_GUIDE, TO_FULL, FADE }

    class Shot(
        val image: ImageBitmap,
        /** Dónde estaba el video en la pantalla, y de qué tamaño era la pantalla. */
        val bounds: Rect,
        val window: Size,
        val kind: Kind,
        private val player: Player,
    ) {
        /** El video ya se dibuja en la superficie nueva. */
        var arrived by mutableStateOf(false)
            private set
        private val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { arrived = true }
        }
        fun watch() = player.addListener(listener)
        fun release() = player.removeListener(listener)
    }

    var shot by mutableStateOf<Shot?>(null)

    /** Lugar del video chico de la guía; null cuando no está en pantalla. */
    var guideBounds by mutableStateOf<Rect?>(null)

    /** Deja la foto puesta y vuelve. Sin foto (equipo antiguo, sin imagen todavía) no hace nada. */
    suspend fun freeze(view: PlayerView?, player: Player, kind: Kind) {
        val taken = withTimeoutOrNull(CAPTURE_MILLIS) { capture(view, player, kind) } ?: return
        shot?.release()
        taken.watch()
        shot = taken
        // Que alcance a dibujarse antes de desmontar el video de abajo
        repeat(2) { withFrameNanos { } }
    }

    private suspend fun capture(view: PlayerView?, player: Player, kind: Kind): Shot? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || view == null) return null
        val surface = view.videoSurfaceView as? SurfaceView ?: return null
        if (player.videoSize.width <= 0 || !surface.holder.surface.isValid || surface.width <= 0) return null
        val scale = minOf(1f, MAX_WIDTH.toFloat() / surface.width)
        val bitmap = Bitmap.createBitmap(
            (surface.width * scale).roundToInt().coerceAtLeast(1),
            (surface.height * scale).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val copied = suspendCancellableCoroutine { next ->
            try {
                PixelCopy.request(surface, bitmap, { if (next.isActive) next.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            } catch (e: IllegalArgumentException) {
                next.resume(false)
            }
        }
        if (!copied) return null
        val at = IntArray(2).also(surface::getLocationInWindow)
        val root = surface.rootView
        return Shot(
            bitmap.asImageBitmap(),
            Rect(at[0].toFloat(), at[1].toFloat(), at[0] + surface.width.toFloat(), at[1] + surface.height.toFloat()),
            Size(root.width.toFloat(), root.height.toFloat()),
            kind,
            player,
        )
    }

    private const val CAPTURE_MILLIS = 150L
    private const val MAX_WIDTH = 1280
}

/** El video entero y centrado en [window]: destino al agrandar, y partida si el celular giró. */
internal fun fitted(image: Size, window: Size): Rect {
    val scale = minOf(window.width / image.width, window.height / image.height)
    val w = image.width * scale
    val h = image.height * scale
    return Rect((window.width - w) / 2f, (window.height - h) / 2f, (window.width + w) / 2f, (window.height + h) / 2f)
}

/** Va encima de todas las pantallas. No recibe toques ni foco. */
@Composable
internal fun VideoTransitionOverlay() {
    val shot = VideoTransition.shot ?: return
    val move = remember(shot) { Animatable(0f) }
    val alpha = remember(shot) { Animatable(1f) }
    var target by remember(shot) { mutableStateOf<Rect?>(null) }
    val configuration = LocalConfiguration.current
    val upright by rememberUpdatedState(configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
    val phone = configuration.smallestScreenWidthDp < 600

    LaunchedEffect(shot) {
        try {
            when (shot.kind) {
                VideoTransition.Kind.TO_GUIDE -> {
                    target = withTimeoutOrNull(WAIT_GUIDE_MILLIS) {
                        snapshotFlow { VideoTransition.guideBounds }.first { it != null }
                    }
                    // La guía recién armada ocupa un par de cuadros: partir después para no saltar
                    repeat(2) { withFrameNanos { } }
                    target = VideoTransition.guideBounds ?: target
                    if (target != null) {
                        move.animateTo(1f, tween(MOVE_MILLIS, easing = FastOutSlowInEasing))
                        withTimeoutOrNull(WAIT_FRAME_MILLIS) { snapshotFlow { shot.arrived }.first { it } }
                    }
                    alpha.animateTo(0f, tween(FADE_MILLIS))
                }
                VideoTransition.Kind.TO_FULL -> {
                    move.animateTo(1f, tween(MOVE_MILLIS, easing = FastOutSlowInEasing))
                    withTimeoutOrNull(WAIT_FRAME_MILLIS) { snapshotFlow { shot.arrived }.first { it } }
                    alpha.animateTo(0f, tween(FADE_MILLIS))
                }
                VideoTransition.Kind.FADE -> {
                    // El celular vuelve a girar al salir del video: se destapa cuando ya giró
                    if (phone) withTimeoutOrNull(WAIT_TURN_MILLIS) { snapshotFlow { upright }.first { it } }
                    repeat(2) { withFrameNanos { } }
                    launch { move.animateTo(1f, tween(LEAVE_MILLIS, easing = FastOutSlowInEasing)) }
                    alpha.animateTo(0f, tween(LEAVE_MILLIS))
                }
            }
        } finally {
            shot.release()
            if (VideoTransition.shot === shot) VideoTransition.shot = null
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val image = Size(shot.image.width.toFloat(), shot.image.height.toFloat())
        val turned = kotlin.math.abs(size.width - shot.window.width) > 2f
        val from = if (turned) fitted(image, size) else shot.bounds
        val to = when (shot.kind) {
            VideoTransition.Kind.TO_GUIDE -> target?.let { t ->
                val inner = fitted(image, t.size)
                inner.translate(t.topLeft)
            } ?: from
            VideoTransition.Kind.TO_FULL -> fitted(image, size)
            VideoTransition.Kind.FADE -> Rect(
                from.left + from.width * 0.04f, from.top + from.height * 0.04f,
                from.right - from.width * 0.04f, from.bottom - from.height * 0.04f,
            )
        }
        val p = move.value
        val backdrop = when (shot.kind) {
            VideoTransition.Kind.TO_GUIDE -> if (target == null) alpha.value else 1f - p
            VideoTransition.Kind.TO_FULL -> 0f
            VideoTransition.Kind.FADE -> alpha.value
        }
        if (backdrop > 0f) drawRect(Color.Black, alpha = backdrop)
        val at = Rect(
            from.left + (to.left - from.left) * p, from.top + (to.top - from.top) * p,
            from.right + (to.right - from.right) * p, from.bottom + (to.bottom - from.bottom) * p,
        )
        drawImage(
            image = shot.image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(shot.image.width, shot.image.height),
            dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
            dstSize = IntSize(at.width.roundToInt(), at.height.roundToInt()),
            alpha = alpha.value,
            filterQuality = FilterQuality.Low,
        )
    }
}

private const val MOVE_MILLIS = 260
private const val FADE_MILLIS = 120
private const val LEAVE_MILLIS = 240
private const val WAIT_GUIDE_MILLIS = 450L
private const val WAIT_FRAME_MILLIS = 700L
private const val WAIT_TURN_MILLIS = 450L
