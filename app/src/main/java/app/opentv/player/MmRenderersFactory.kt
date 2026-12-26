/*
 * MM IPTV — audio por software de respaldo.
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.player

import android.content.Context
import android.os.Handler
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Igual que la fábrica estándar, pero agrega al final el decodificador de audio FFmpeg
 * (AC-3, E-AC-3, DTS, MP2…). Va después de los decodificadores del equipo, así que solo se usa
 * cuando el equipo no sabe reproducir ese audio: el típico canal que se ve pero no suena.
 *
 * Si la librería no estuviera o no calzara con esta versión del reproductor, se ignora y la
 * reproducción sigue como antes.
 */
@UnstableApi
class MmRenderersFactory(
    context: Context,
    /** Cuánto atrasar la voz respecto de la imagen, en microsegundos. Negativo la adelanta. */
    private val audioSyncUs: () -> Long = { 0L },
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink? = super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)?.let { sink ->
        // La imagen sigue el reloj del sonido: correr ese reloj corrige el desfase del equipo o del parlante
        object : ForwardingAudioSink(sink) {
            override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
                val position = super.getCurrentPositionUs(sourceEnded)
                return if (position == AudioSink.CURRENT_POSITION_NOT_SET) position else maxOf(0L, position + audioSyncUs())
            }
        }
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        super.buildAudioRenderers(
            context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
            audioSink, eventHandler, eventListener, out,
        )
        try {
            out.add(androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
        } catch (t: Throwable) {
            Log.w("MmRenderersFactory", "Decodificador de audio FFmpeg no disponible", t)
        }
    }
}
