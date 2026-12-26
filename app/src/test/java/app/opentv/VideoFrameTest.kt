package app.opentv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFrameTest {
    private fun picture(left: Int, top: Int, right: Int, bottom: Int) = IntArray(320 * 180) { i ->
        val x = i % 320; val y = i / 320
        if (x in left until 320 - right && y in top until 180 - bottom) 0xFF8080C0.toInt() else 0xFF101010.toInt()
    }

    @Test fun `marco negro por los cuatro lados se quita`() =
        assertEquals(1.25f, borderZoom(picture(32, 18, 32, 18), 320, 180)!!, 0.01f)

    @Test fun `solo franjas arriba y abajo no recorta los lados`() =
        assertEquals(1f, borderZoom(picture(0, 22, 0, 22), 320, 180)!!, 0f)

    @Test fun `manda el lado con menos borde`() =
        assertEquals(1f, borderZoom(picture(32, 18, 0, 18), 320, 180)!!, 0f)

    @Test fun `pantalla en negro no decide`() = assertNull(borderZoom(IntArray(320 * 180), 320, 180))

    @Test fun `todos los modos con zoom cambian la imagen en una pantalla 16 9`() {
        for (z in listOf(105, 110, 115, 125, 133)) {
            assertEquals(1920f * z / 100, frameSize(z, 1920f, 1080f, 1f).width, 0.5f)
        }
        assertEquals(1440f, frameSize(VideoAspect.CLASSIC, 1920f, 1080f, 1f).width, 0.5f)
        assertTrue(VideoAspect.options.map { it.first }.distinct().size == VideoAspect.options.size)
    }
}
