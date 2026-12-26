package app.opentv

import androidx.media3.common.C
import app.opentv.player.StartGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartGateTest {
    private val v = C.TRACK_TYPE_VIDEO
    private val a = C.TRACK_TYPE_AUDIO
    private fun conImagen() = StartGate().apply { videoTrack(); tracksReady() }

    @Test fun laVozEsperaALaImagen() = with(conImagen()) {
        assertNull(map(a, 0, true))
        assertNull(map(v, 100_000, false))
        assertNull(map(a, 2_000_000, true))
        assertEquals(0L, map(v, 3_000_000, true))
        assertNull(map(a, 2_900_000, true)) // sonido anterior a la imagen
        assertEquals(20_000L, map(a, 3_020_000, true))
        assertEquals(40_000L, map(v, 3_040_000, false))
    }

    @Test fun radioParteDeInmediato() = with(StartGate().apply { tracksReady() }) {
        assertEquals(0L, map(a, 5_000_000, true))
        assertEquals(20_000L, map(a, 5_020_000, true))
    }

    @Test fun siLaImagenNuncaLlegaSeOyeIgual() = with(conImagen()) {
        assertNull(map(a, 0, true))
        assertEquals(0L, map(a, StartGate.MAX_WAIT_US + 1, true))
    }

    @Test fun unReinicioDelCanalNoDejaMudo() = with(conImagen()) {
        map(v, 90_000_000, true)
        assertEquals(-90_000_000L, map(a, 0, true))
    }

    @Test fun alReconectarVuelveAEsperar() = with(conImagen()) {
        map(v, 0, true); reset()
        assertNull(map(a, 1_000, true))
        assertEquals(0L, map(v, 2_000, true))
    }
}
