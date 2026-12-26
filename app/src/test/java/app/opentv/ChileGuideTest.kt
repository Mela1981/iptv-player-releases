package app.opentv

import app.opentv.core.DeviceCountry
import app.opentv.data.parser.ChannelNameNormalizer
import app.opentv.data.repo.EpgMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La guía de Chile: que se elija por el lugar del equipo y que calce con los canales de verdad. */
class ChileGuideTest {

    private val guide = listOf(
        "Canal.13.de.Chile.cl", "Canal.24.Horas.(Chile).cl", "Canal.Chilevisión.(CHV).cl",
        "Canal.Mega.(Chile).cl", "Canal.TVN.(Chile).cl", "Canal.La.Red.(Chile).cl",
        "Canal.CNN.Chile.cl", "Canal.TNT.(Chile).cl", "TV.Chile.cl",
        "Mega.es", "TNT.es", "Canal.24.Horas.es",
    )
    private val index = EpgMatcher.buildIndex(guide.map { it to it.replace('.', ' ') })

    private fun match(name: String): String? {
        val n = ChannelNameNormalizer.normalize(name)
        return index.match(n.groupKey, n.region ?: "CL")
    }

    @Test
    fun `los canales chilenos calzan con su guia`() {
        assertEquals("Canal.24.Horas.(Chile).cl", match("Canal 24 Horas"))
        assertEquals("Canal.24.Horas.(Chile).cl", match("CL: 24 Horas FHD"))
        assertEquals("Canal.Chilevisión.(CHV).cl", match("Chilevision HD"))
        assertEquals("Canal.13.de.Chile.cl", match("Canal 13"))
        assertEquals("Canal.Mega.(Chile).cl", match("Mega"))
        assertEquals("Canal.TVN.(Chile).cl", match("TVN"))
        assertEquals("Canal.La.Red.(Chile).cl", match("La Red"))
        assertEquals("Canal.TNT.(Chile).cl", match("TNT"))
    }

    @Test
    fun `los canales que no trae la guia quedan sin programacion y no con una equivocada`() {
        assertNull(match("Canal 13.2"))
        assertNull(match("Canal 13C"))
    }

    @Test
    fun `manda el lugar del equipo y no su idioma`() {
        assertEquals("CL", DeviceCountry.from("cl", "cl", "America/Santiago", "ES").first())
        assertEquals("CL", DeviceCountry.from("", null, "America/Santiago", "US").first())
        assertEquals("ES", DeviceCountry.from(null, null, "UTC", "ES").first())
    }
}
