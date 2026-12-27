package app.opentv

import app.opentv.licencia.LicenciaGuardada
import app.opentv.licencia.LicenciaRules as R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenciaRulesTest {
    private val ahora = 1_798_100_000_000L
    private fun fecha(dias: Int) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ahora + dias * R.DIA))
    private fun lic(estado: String = "activa", vence: String = "", tipo: String = "Mensual", gracia: Int = 3, hace: Long = 0) =
        LicenciaGuardada("ABCDEFGHJKLM", estado, tipo, vence, gracia, ahora - hace)

    @Test fun codigos() {
        assertEquals("ABCDEFGH2345", R.normalizar(" abcd-efgh 2345 "))
        assertEquals("ABCD-EFGH-2345", R.bonito("abcdefgh2345"))
    }

    @Test fun sinLicenciaEsBasica() = assertFalse(R.completa(null, ahora))

    @Test fun vencimientoYGracia() {
        assertTrue(R.completa(lic(vence = fecha(0)), ahora))
        assertTrue(R.completa(lic(vence = fecha(-3)), ahora))
        assertFalse(R.completa(lic(vence = fecha(-4)), ahora))
        assertFalse(R.completa(lic(vence = fecha(-1), tipo = "Prueba 7 días", gracia = 0), ahora))
        assertTrue(R.completa(lic(vence = "", tipo = "Definitiva"), ahora))
    }

    @Test fun estadosQueNoHabilitan() {
        for (e in listOf("pausada", "vencida", "otro_equipo", "no_existe", "")) assertFalse(e, R.completa(lic(estado = e), ahora))
    }

    @Test fun sinInternet() {
        assertTrue(R.completa(lic(hace = 7 * R.DIA), ahora))
        assertFalse(R.completa(lic(hace = 7 * R.DIA + 1), ahora))
        assertFalse(R.completa(lic(hace = -2 * R.DIA), ahora))
    }

    @Test fun tresDiasGratis() {
        assertEquals(3 * R.DIA, R.gratisRestante(0L, 0L, ahora))
        assertEquals(3 * R.DIA, R.gratisRestante(ahora, ahora, ahora))
        assertEquals(1L, R.gratisRestante(ahora - 3 * R.DIA + 1, 0L, ahora))
        assertEquals(0L, R.gratisRestante(ahora - 3 * R.DIA, 0L, ahora))
        // Atrasar el reloj no devuelve días
        assertEquals(0L, R.gratisRestante(ahora - 3 * R.DIA, ahora, ahora - 2 * R.DIA))
        assertTrue(R.RELOJ_MINIMO < ahora)
    }

    @Test fun reinstalarNoDaMasDias() {
        // Recién instalada, pero el equipo ya llevaba 3 días: se acabó
        assertEquals(0L, R.gratisRestante(R.inicioGratis(ahora, 3 * R.DIA, ahora), ahora, ahora))
        assertEquals(2 * R.DIA, R.gratisRestante(R.inicioGratis(ahora, R.DIA, ahora), ahora, ahora))
        // Un equipo nuevo parte con sus 3 días
        assertEquals(3 * R.DIA, R.gratisRestante(R.inicioGratis(0L, 0L, ahora), ahora, ahora))
        // El servicio nunca devuelve días ya usados
        assertEquals(ahora - 2 * R.DIA, R.inicioGratis(ahora - 2 * R.DIA, 0L, ahora))
        assertEquals(ahora, R.inicioGratis(ahora, -5L, ahora))
    }

    @Test fun soloLaPagadaEsPro() {
        for (t in listOf("Mensual", "6 meses", "Anual", "Definitiva")) assertTrue(t, R.esPro(lic(tipo = t), ahora))
        assertFalse(R.esPro(lic(tipo = "Prueba 7 días", vence = fecha(5)), ahora))
        assertFalse(R.esPro(lic(vence = fecha(-4)), ahora))
        assertFalse(R.esPro(null, ahora))
    }

    @Test fun textos() {
        assertEquals("Versión gratis: te quedan 3 días.", R.describir(null, ahora, 3 * R.DIA))
        assertEquals("Versión gratis: te queda menos de 1 día.", R.describir(null, ahora, R.DIA))
        assertTrue(R.describir(null, ahora, 0L).startsWith("Tus 3 días gratis terminaron."))
        assertTrue(R.describir(lic(vence = fecha(9)), ahora, 0L).startsWith("Versión de pago activada. Licencia mensual, vence el "))
        assertEquals("Versión de pago activada. Licencia definitiva, no vence.", R.describir(lic(tipo = "Definitiva"), ahora, 0L))
        assertTrue(R.describir(lic(tipo = "Prueba 7 días", vence = fecha(2)), ahora, 0L).startsWith("Prueba activada."))
        assertNull(R.avisoGratis(0L))
        assertTrue(R.avisoGratis(2 * R.DIA)!!.contains("quedan 2 días"))
    }

    @Test fun avisos() {
        assertNull(R.aviso(lic(vence = fecha(8)), ahora))
        assertTrue(R.aviso(lic(vence = fecha(7)), ahora)!!.contains("7 días"))
        assertTrue(R.aviso(lic(vence = fecha(1)), ahora)!!.contains("mañana"))
        assertTrue(R.aviso(lic(vence = fecha(0)), ahora)!!.contains("hoy"))
        assertTrue(R.aviso(lic(vence = fecha(-1)), ahora)!!.contains("venció"))
        assertNull(R.aviso(lic(vence = ""), ahora))
    }
}
