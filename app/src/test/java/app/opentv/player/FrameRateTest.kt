package app.opentv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateTest {
    private fun measure(fps: Double, frames: Int = 70, roundUs: Long = 11): Float? {
        val meter = FrameRateMeter()
        return (0 until frames).firstNotNullOfOrNull { meter.add((it * 1_000_000 / fps).toLong() / roundUs * roundUs) }
    }
    private fun modes(vararg hz: Float) = hz.mapIndexed { i, r -> ScreenMode(i + 1, 1920, 1080, r) }

    @Test fun distingueLasVelocidadesParecidas() {
        for (fps in listOf(23.976f, 24f, 25f, 29.97f, 30f, 50f, 59.94f, 60f)) assertEquals(fps, measure(fps.toDouble()))
        assertEquals(25f, measure(25.0, roundUs = 1_000))
    }
    @Test fun noInventaVelocidades() { assertNull(measure(17.0)); assertNull(measure(25.0, frames = 40)) }
    @Test fun unSaltoDeLaSenalEmpiezaDeNuevo() {
        val meter = FrameRateMeter()
        repeat(40) { assertNull(meter.add(it * 40_000L)) }
        repeat(60) { assertNull(meter.add(9_000_000L + it * 40_000L)) }
        assertEquals(25f, meter.add(9_000_000L + 60 * 40_000L))
    }
    @Test fun eligeElModoQueCalza() {
        val all = modes(60f, 59.94f, 50f, 30f, 25f, 24f, 23.976f)
        assertEquals(50f, bestScreenMode(25f, all[0], all)?.refreshRate)
        assertEquals(50f, bestScreenMode(50f, all[0], all)?.refreshRate)
        assertEquals(60f, bestScreenMode(30f, all[2], all)?.refreshRate)
        assertEquals(23.976f, bestScreenMode(23.976f, all[0], all)?.refreshRate)
    }
    @Test fun noCambiaSiNoHaceFaltaONoSePuede() {
        val all = modes(60f, 50f)
        assertNull(bestScreenMode(30f, all[0], all))
        assertNull(bestScreenMode(59.94f, all[0], all))
        assertNull(bestScreenMode(25f, all[0], modes(60f)))
        assertNull(bestScreenMode(25f, all[0], all.map { if (it.refreshRate == 50f) it.copy(width = 1280, height = 720) else it }))
    }
}
