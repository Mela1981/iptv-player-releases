package app.opentv

import app.opentv.player.PlaybackErrors as E
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorsTest {
    @Test fun canalSinSenal() = assertTrue(E.describeStartup(null, 0, null).startsWith("Falla del canal"))
    @Test fun canalConDatosSinImagen() = assertTrue(E.describeStartup(null, 50_000, null).contains("dañada o protegida"))
    @Test fun servidorNoResponde() = assertTrue(E.describeStartup(IOException(SocketTimeoutException()), 0, null).contains("no responde"))
    @Test fun equipoNoPuede() = E.describeStartup(null, 9_000_000, "HEVC 3840x2160").let {
        assertTrue(it.startsWith("Falla de este equipo")); assertTrue(it.contains("HEVC 3840x2160"))
    }
    @Test fun codigos() {
        for (c in listOf(401, 403, 404, 429, 502)) assertTrue(E.describeHttpStatus(c).let { it.startsWith("Falla del canal") && "$c" in it })
    }
    @Test fun formatos() {
        assertEquals("HEVC 3840x2160", E.formatName("video/hevc", 3840, 2160))
        assertEquals("H.264", E.formatName("video/avc", -1, -1))
        assertEquals(null, E.formatName(null, 0, 0))
    }
}
