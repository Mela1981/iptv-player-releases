/*
 * MM IPTV — qué quiere decir una frase dicha por voz. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.voice

import java.text.Normalizer
import java.util.Locale

/** Una orden entendida. No usa internet ni inteligencia artificial: son reglas para frases comunes. */
sealed interface VoiceCommand {
    /** "Pon Chilevisión". Si no hay un canal así, se busca [text]. */
    data class Play(val text: String) : VoiceCommand
    /** "¿Dónde dan el partido?" */
    data class Find(val text: String) : VoiceCommand
    /** "¿Qué están dando en Mega?" */
    data class WhatsOn(val channel: String) : VoiceCommand
    /** "Busca Gladiador" */
    data class Search(val text: String) : VoiceCommand
    /** "Abre películas" */
    data class Go(val place: String) : VoiceCommand

    companion object {
        private val POLITE = Regex("^(?:oye|hola|ya|porfa|por favor|me puedes|puedes|podrias|quiero que)\\s+")
        private val POLITE_END = Regex("\\s+(?:porfa|porfavor|por favor|gracias)$")
        private const val AIRING =
            "(?:estan\\s+|esta\\s+)?(?:dan|dando|dara|daran|den|pasan|pasando|transmiten|transmitiendo|muestran|mostrando|ponen|sale|esta|estan|es|juega|juegan|empieza)"
        private val WHERE = Regex("^(?:en\\s+)?(?:donde|que canal|cual canal|a que hora|cuando)\\s+(?:se\\s+)?(?:puedo ver|ver|veo|$AIRING)\\s+(.+)$")
        private val WHATS_ON = Regex("^que\\s+(?:hay|$AIRING)(?:\\s+(?:ahora|hoy))?\\s+en\\s+(.+)$")
        private val WHATS_ON_ALL = Regex("^que\\s+(?:hay|$AIRING)(?:\\s+(?:ahora|hoy|en vivo))*$")
        private val SEARCH = Regex("^(?:busca|buscame|buscar|encuentra|encuentrame)\\s+(.+)$")
        private val OPEN = Regex(
            "^(?:pon|poner|ponme|ponga|pone|coloca|cambia a|cambia al|cambiame a|cambiame al|cambiar a|sintoniza|abre|abreme|abrir|" +
                "ve a|ve al|ir a|ir al|anda a|anda al|quiero ver|ver|muestra|muestrame|reproduce)\\s+(.+)$",
        )
        private val VOD = Regex("^(?:(?:la|una|el|un)\\s+)?(?:pelicula|peli|serie)\\s+(?:de\\s+|llamada\\s+)?(.+)$")
        private val ARTICLE = Regex("^(?:el|la|los|las|un|una)\\s+")
        private val WHEN_END = Regex("\\s+(?:ahora|hoy|esta noche|en vivo)$")
        private val PLACES = mapOf(
            "inicio" to "home", "el inicio" to "home",
            "peliculas" to "movies", "las peliculas" to "movies",
            "series" to "series", "las series" to "series",
            "tv" to "live", "tv en vivo" to "live", "la tv" to "live", "tele" to "live", "la tele" to "live",
            "television" to "live", "la television" to "live", "canales" to "live", "los canales" to "live",
            "historial" to "history", "mi historial" to "history",
            "ajustes" to "settings", "los ajustes" to "settings", "configuracion" to "settings", "la configuracion" to "settings",
        )
        private val TV_WORDS = setOf("tv", "la tv", "tele", "la tele", "television", "la television", "vivo")

        /** Minúsculas, sin tildes ni signos. */
        fun plain(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9+&]+"), " ")
                .trim()

        /** Null solo si no se oyó nada. */
        fun parse(heard: String): VoiceCommand? {
            var t = plain(heard)
            repeat(2) { t = t.replace(POLITE, "") }
            t = t.replace(POLITE_END, "").trim()
            if (t.isEmpty()) return null

            WHATS_ON.find(t)?.let { m ->
                val what = m.groupValues[1]
                return if (what in TV_WORDS) Go("home") else WhatsOn(what)
            }
            if (WHATS_ON_ALL.matches(t)) return Go("home")
            WHERE.find(t)?.let { return Find(it.groupValues[1].replace(WHEN_END, "").replace(ARTICLE, "")) }
            SEARCH.find(t)?.let { return Search(title(it.groupValues[1])) }
            val rest = OPEN.find(t)?.groupValues?.get(1) ?: t
            PLACES[rest]?.let { return Go(it) }
            VOD.find(rest)?.let { return Search(it.groupValues[1]) }
            return Play(rest)
        }

        private fun title(text: String) = VOD.find(text)?.groupValues?.get(1) ?: text

        // ---- Canales ------------------------------------------------------------------------

        private val NUMBERS = mapOf(
            "dos" to "2", "tres" to "3", "cuatro" to "4", "cinco" to "5", "siete" to "7", "nueve" to "9",
            "once" to "11", "trece" to "13", "veinticuatro" to "24",
        )
        private val NICKNAMES = mapOf("chv" to "chilevision", "t v n" to "tvn", "television nacional" to "tvn", "24 h" to "24 horas")

        /** Clave para comparar nombres de canal: "Canal 24 Horas" y "veinticuatro horas" dan lo mismo. */
        fun channelKey(name: String): String {
            val words = plain(name).split(' ').map { NUMBERS[it] ?: it }.toMutableList()
            val joined = words.joinToString(" ")
            NICKNAMES[joined]?.let { return it.replace(" ", "") }
            if (words.size > 1 && words.first() == "canal") words.removeAt(0)
            return words.joinToString("")
        }

        /**
         * El nombre de [names] que se pidió, o null si no está claro. Exacto primero; si no, uno solo
         * que empiece igual ("discovery" con tres Discovery no se adivina: se busca).
         */
        fun pickChannel(asked: String, names: Collection<String>): String? {
            // "la red" es un canal: se prueba tal cual y recién después sin el artículo
            for (form in listOf(asked, plain(asked).replace(ARTICLE, "")).distinct()) {
                val key = channelKey(form)
                if (key.isEmpty()) continue
                names.firstOrNull { channelKey(it) == key }?.let { return it }
                if (key.length >= 3) {
                    val close = names.filter { channelKey(it).startsWith(key) }
                    if (close.map(::channelKey).distinct().size == 1) return close.first()
                }
            }
            return null
        }

        // ---- Programas ----------------------------------------------------------------------

        private val MATCH_WORDS = setOf("partido", "partidos", "futbol", "el futbol", "partido de futbol")

        /** Lo que se busca en los títulos de la guía. "El partido" casi nunca viene escrito así. */
        fun titleTerms(asked: String): List<String> {
            val t = plain(asked).replace(ARTICLE, "")
            if (t in MATCH_WORDS) return listOf("futbol", "partido", " vs", "copa", "liga", "campeonato nacional", "eliminatorias")
            val team = Regex("^(?:partido\\s+(?:de|del|entre)\\s+)(?:(?:la|el|los)\\s+)?(.+)$").find(t)?.groupValues?.get(1)
            return listOf(team ?: t)
        }

        /** Patrón de LIKE que no distingue tildes: cada vocal y la n calzan con cualquier letra. */
        fun likePattern(term: String): String =
            "%" + term.trim().map { if (it in "aeioun") '_' else it }.joinToString("").replace(' ', '%') + "%"

        /** Confirma lo que el patrón dejó pasar de más: todas las palabras, al comienzo de alguna palabra. */
        fun titleMatches(title: String, term: String): Boolean {
            val t = " " + plain(title) + " "
            return plain(term).split(' ').filter { it.isNotEmpty() }.all { " $it" in t }
        }
    }
}
