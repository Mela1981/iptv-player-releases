package app.opentv

import app.opentv.voice.VoiceCommand
import app.opentv.voice.VoiceCommand.Companion.likePattern
import app.opentv.voice.VoiceCommand.Companion.parse
import app.opentv.voice.VoiceCommand.Companion.pickChannel
import app.opentv.voice.VoiceCommand.Companion.titleMatches
import app.opentv.voice.VoiceCommand.Companion.titleTerms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandTest {
    private val channels = listOf(
        "Canal 13", "Canal 13C", "Canal 24 Horas", "Chilevision", "Mega", "Mega 2", "TVN", "La Red", "CNN Chile",
        "ESPN", "ESPN 2", "Discovery Channel", "Discovery Kids", "Cartoon Network",
    )

    private fun channel(said: String) = (parse(said) as? VoiceCommand.Play)?.let { pickChannel(it.text, channels) }

    @Test fun `pone el canal que se pide`() {
        assertEquals("Chilevision", channel("Pon Chilevisión"))
        assertEquals("Chilevision", channel("ponme CHV por favor"))
        assertEquals("Canal 13", channel("cambia al canal 13"))
        assertEquals("Canal 13", channel("pon el trece"))
        assertEquals("Canal 13C", channel("pon canal 13C"))
        assertEquals("Canal 24 Horas", channel("quiero ver veinticuatro horas"))
        assertEquals("La Red", channel("pon la red"))
        assertEquals("Mega", channel("Mega"))
        assertEquals("ESPN 2", channel("pon ESPN dos"))
        assertEquals("Cartoon Network", channel("pon cartoon"))
    }

    @Test fun `si no esta claro no adivina`() {
        assertNull(channel("pon discovery"))
        assertNull(channel("pon Gladiador"))
    }

    @Test fun `entiende preguntas por la guia`() {
        assertEquals(VoiceCommand.Find("partido"), parse("¿Dónde dan el partido?"))
        assertEquals(VoiceCommand.Find("partido de la roja"), parse("en qué canal están dando el partido de la Roja hoy"))
        assertEquals(VoiceCommand.Find("noticias"), parse("a qué hora dan las noticias"))
        assertEquals(VoiceCommand.WhatsOn("mega"), parse("¿Qué están dando en Mega?"))
        assertEquals(VoiceCommand.Go("home"), parse("qué están dando ahora"))
        assertEquals(VoiceCommand.Go("home"), parse("qué hay en la tele"))
    }

    @Test fun `busca y abre secciones`() {
        assertEquals(VoiceCommand.Search("gladiador"), parse("busca la película Gladiador"))
        assertEquals(VoiceCommand.Search("gladiador"), parse("quiero ver la película Gladiador"))
        assertEquals(VoiceCommand.Go("movies"), parse("abre películas"))
        assertEquals(VoiceCommand.Go("settings"), parse("abre los ajustes"))
        assertNull(parse("  "))
    }

    @Test fun `calza titulos con tildes y sin confundir palabras`() {
        assertTrue(titleMatches("Fútbol: Colo-Colo vs. U. de Chile", "futbol"))
        assertTrue(titleMatches("Fútbol: Colo-Colo vs. U. de Chile", " vs"))
        assertFalse(titleMatches("Obligados a vivir", "liga"))
        assertEquals("%f_tb_l%", likePattern("futbol"))
        assertEquals(listOf("colo colo"), titleTerms("partido de Colo Colo"))
        assertTrue("futbol" in titleTerms("el partido"))
    }
}
