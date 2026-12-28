/*
 * This file is part of MM IPTV, based on OpenTV.
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import app.opentv.data.model.SourceKind
import app.opentv.pairing.PairingForm
import app.opentv.pairing.PairingPage
import app.opentv.pairing.PegarLista
import app.opentv.pairing.PegarLista.Datos
import app.opentv.pairing.PegarLista.Tipo
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PegarListaTest {
    private val xt = Datos(Tipo.XTREAM, "http://ejemplo.com:8080", "ana", "c1ave")

    private fun va(texto: String, espera: Datos?) = assertThat(PegarLista.leer(texto)).isEqualTo(espera)

    @Test
    fun enlaceCompleto() {
        va("http://ejemplo.com:8080/get.php?username=ana&password=c1ave&type=m3u_plus&output=ts", xt)
        va("Hola! tu lista: http://ejemplo.com:8080/get.php?username=ana&amp;password=c1ave&amp;type=m3u_plus, saludos", xt)
        va("ejemplo.com:8080/player_api.php?username=ana&password=c1ave", xt)
        va("https://ejemplo.com/get.php?username=ana%40x.cl&password=a%2Bb%26c", Datos(Tipo.XTREAM, "https://ejemplo.com", "ana@x.cl", "a+b&c"))
        va("http://ejemplo.com/get.php?username=ana&password=a+b", Datos(Tipo.XTREAM, "http://ejemplo.com", "ana", "a+b"))
    }

    @Test
    fun mensajeConDatos() {
        va("Servidor: http://ejemplo.com:8080\nUsuario: ana\nContraseña: c1ave", xt)
        va("*Servidor:* http://ejemplo.com:8080/\n*Usuario:* ana\n*Clave:* c1ave\nVence: 30/12", xt)
        va("HOST = ejemplo.com\nPORT = 8080\nUSER = ana\nPASS = c1ave", xt)
        va("http://ejemplo.com:8080\nusername: ana password: c1ave", xt)
        va("SERVIDOR: http://ejemplo.com:8080\nUSUARIO: ana\nCONTRASEÑA: c1ave", xt)
        va("URL: http://ejemplo.com:8080, Usuario: ana, Password: c1ave", xt)
        va("Servidor:\nhttp://ejemplo.com:8080\nUsuario:\nana\nContraseña:\nc1ave", xt)
    }

    @Test
    fun listaM3uYGuia() {
        va("http://ejemplo.com/mi/lista.m3u", Datos(Tipo.M3U, "http://ejemplo.com/mi/lista.m3u"))
        va("Lista: https://ejemplo.com/a.m3u8?k=1 guía https://ejemplo.com/g.xml.gz",
            Datos(Tipo.M3U, "https://ejemplo.com/a.m3u8?k=1", guia = "https://ejemplo.com/g.xml.gz"))
        va("Portal: http://ejemplo.com/c/ MAC: 00:1a:79:aa:bb:cc", Datos(Tipo.STALKER, "http://ejemplo.com/c", mac = "00:1A:79:AA:BB:CC"))
    }

    @Test
    fun faltanDatos() {
        listOf("", "hola", "http://ejemplo.com:8080", "http://ejemplo.com:8080\nUsuario: ana", "Usuario: ana\nClave: c1ave",
            "Servidor: http://ejemplo.com\nUsuario:\nContraseña: x", "http://ejemplo.com/get.php").forEach {
            if (it.endsWith("get.php")) assertThat(PegarLista.leer(it)?.tipo).isEqualTo(Tipo.M3U) else va(it, null)
        }
    }

    @Test
    fun formularioDelCelular() {
        val a = PairingForm.borrador(mapOf("pega" to "http://ejemplo.com:8080/get.php?username=ana&password=c1ave"))!!
        assertThat(a.kind).isEqualTo(SourceKind.XTREAM)
        assertThat(a.name).isEqualTo("Mi lista")
        assertThat(a.password).isEqualTo("c1ave")
        val b = PairingForm.borrador(mapOf("kind" to "xtream", "url" to "ejemplo.com", "username" to "ana", "password" to "x", "name" to "Casa"))!!
        assertThat(b.url).isEqualTo("ejemplo.com")
        assertThat(b.name).isEqualTo("Casa")
        assertThat(PairingForm.borrador(mapOf("kind" to "xtream", "url" to "ejemplo.com", "username" to "ana"))).isNull()
        assertThat(PairingForm.borrador(mapOf("kind" to "m3u", "url" to "http://e.cl/l.m3u"))!!.kind).isEqualTo(SourceKind.M3U)
        assertThat(PairingForm.falta(mapOf("pega" to "#EXTM3U\n#EXTINF"))).contains("enlace")
        assertThat(PairingForm.servidor("http://ejemplo.com:8080/x?password=1")).isEqualTo("ejemplo.com")
    }

    @Test
    fun laPaginaNoDejaEntrarCodigo() {
        val h = PairingPage.form("t", null, mapOf("pega" to "</textarea><script>x</script>", "url" to "\"><i>"))
        assertThat(h).doesNotContain("<script>x")
        assertThat(h).doesNotContain("\"><i>")
    }
}
