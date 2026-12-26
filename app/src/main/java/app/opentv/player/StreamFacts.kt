/*
 * MM IPTV — qué pasó de verdad con un canal que no se ve. GPL-3.0-or-later.
 */
package app.opentv.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/**
 * Anota lo que llega del servidor mientras un canal arranca: cuántos datos, qué formato de video y
 * el último error de conexión. Con eso el mensaje dice si la falla es del canal o del equipo.
 */
@OptIn(UnstableApi::class)
internal class StreamFacts(private val next: TransferListener?) : TransferListener, AnalyticsListener {
    private val bytes = AtomicLong()
    val receivedBytes: Long get() = bytes.get()
    @Volatile var lastLoadError: IOException? = null
        private set
    @Volatile var video: Format? = null
        private set

    fun reset() {
        bytes.set(0)
        lastLoadError = null
        video = null
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        next?.onTransferInitializing(source, dataSpec, isNetwork)
    }
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        next?.onTransferStart(source, dataSpec, isNetwork)
    }
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) bytes.addAndGet(bytesTransferred.toLong())
        next?.onBytesTransferred(source, dataSpec, isNetwork, bytesTransferred)
    }
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        next?.onTransferEnd(source, dataSpec, isNetwork)
    }

    override fun onLoadError(
        eventTime: AnalyticsListener.EventTime,
        loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData,
        error: IOException,
        wasCanceled: Boolean,
    ) {
        if (!wasCanceled) lastLoadError = error
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        video = format
    }
}
