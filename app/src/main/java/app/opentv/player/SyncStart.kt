/*
 * MM IPTV — la imagen y la voz parten juntas. GPL-3.0-or-later.
 */
package app.opentv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor

/**
 * Decide desde qué instante se reproduce un canal en vivo.
 *
 * Al entrar a mitad de una transmisión, el sonido se puede reproducir de inmediato, pero la imagen
 * no puede empezar hasta el próximo cuadro completo, que puede tardar varios segundos. Sin esto se
 * oye la voz con la imagen congelada. Aquí se descarta el sonido anterior a ese cuadro y los dos
 * parten de cero al mismo tiempo; de paso, el búfer cuenta solo lo que de verdad se puede ver.
 */
internal class StartGate {
    private var hasVideo = false
    private var tracksKnown = false
    private var base = C.TIME_UNSET
    private var firstAudio = C.TIME_UNSET

    val isOpen: Boolean get() = base != C.TIME_UNSET

    fun videoTrack() { hasVideo = true }
    fun tracksReady() { tracksKnown = true }

    fun reset() {
        base = C.TIME_UNSET
        firstAudio = C.TIME_UNSET
    }

    /** Hora corregida de la muestra, o null si hay que descartarla. */
    fun map(type: Int, timeUs: Long, keyframe: Boolean): Long? {
        if (!isOpen) when (type) {
            C.TRACK_TYPE_VIDEO -> if (keyframe) base = timeUs
            C.TRACK_TYPE_AUDIO -> {
                if (firstAudio == C.TIME_UNSET) firstAudio = timeUs
                // Radio, o un canal cuya imagen nunca llega: mejor oírlo que no tener nada
                if ((tracksKnown && !hasVideo) || timeUs - firstAudio > MAX_WAIT_US) base = timeUs
            }
        }
        if (!isOpen) return null
        val shifted = timeUs - base
        // Un salto grande hacia atrás no es sonido viejo: el canal reinició su reloj
        return if (shifted in -MAX_WAIT_US until 0) null else shifted
    }

    companion object {
        const val MAX_WAIT_US = 10_000_000L
    }
}

/** La fábrica de siempre, con [StartGate] en los canales en vivo MPEG-TS. */
@OptIn(UnstableApi::class)
internal class LiveExtractorsFactory(private val isLive: () -> Boolean) : ExtractorsFactory {
    // Muchos canales marcan sus cuadros completos de una forma que Media3 ignora de fábrica, y el
    // reproductor espera de más (o para siempre) antes de mostrar la imagen.
    private val base = DefaultExtractorsFactory()
        .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)

    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        base.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    override fun createExtractors(): Array<Extractor> = wrap(base.createExtractors())

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        wrap(base.createExtractors(uri, responseHeaders))

    private fun wrap(all: Array<Extractor>): Array<Extractor> {
        if (!isLive()) return all
        // Solo para comparar en pruebas: adb shell setprop log.tag.MMSyncOff DEBUG
        if (android.util.Log.isLoggable("MMSyncOff", android.util.Log.DEBUG)) return all
        return Array(all.size) { i -> all[i].let { if (it.underlyingImplementation is TsExtractor) SyncExtractor(it) else it } }
    }
}

@OptIn(UnstableApi::class)
private class SyncExtractor(private val inner: Extractor) : Extractor {
    private val gate = StartGate()

    override fun sniff(input: ExtractorInput): Boolean = inner.sniff(input)
    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = inner.read(input, seekPosition)
    override fun release() = inner.release()
    override fun getUnderlyingImplementation(): Extractor = inner.underlyingImplementation

    override fun seek(position: Long, timeUs: Long) {
        gate.reset()
        inner.seek(position, timeUs)
    }

    override fun init(output: ExtractorOutput) = inner.init(object : ExtractorOutput {
        override fun track(id: Int, type: Int): TrackOutput {
            if (type == C.TRACK_TYPE_VIDEO) gate.videoTrack()
            return SyncTrack(output.track(id, type), type, gate)
        }
        override fun endTracks() {
            gate.tracksReady()
            output.endTracks()
        }
        override fun seekMap(seekMap: SeekMap) = output.seekMap(seekMap)
    })
}

@OptIn(UnstableApi::class)
private class SyncTrack(
    private val out: TrackOutput,
    private val type: Int,
    private val gate: StartGate,
) : TrackOutput {
    override fun format(format: Format) = out.format(format)

    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int =
        out.sampleData(input, length, allowEndOfInput, sampleDataPart)

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) =
        out.sampleData(data, length, sampleDataPart)

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        val time = gate.map(type, timeUs, flags and C.BUFFER_FLAG_KEY_FRAME != 0) ?: return
        out.sampleMetadata(time, flags, size, offset, cryptoData)
    }
}
