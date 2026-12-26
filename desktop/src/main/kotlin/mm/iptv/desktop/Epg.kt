/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants

/** Limpieza de nombres de canales, igual que en la app Android. */
object Names {
    private val prefix = Regex("""^\s*([A-Za-z]{2,3})\s*[|:\-–—]\s*""")
    private val quality = Regex("""\b(FHD|UHD|HD|SD|4K|8K|HEVC|H\.?265|1080P|720P|FULL\s?HD)\b""", RegexOption.IGNORE_CASE)
    private val decorations = Regex("""[®©™★]|\((fibra|backup|alt|op\s*\d*|bk)\)""", RegexOption.IGNORE_CASE)
    private val marks = Regex("""\p{Mn}+""")

    fun region(name: String): String? = prefix.find(name)?.groupValues?.get(1)?.uppercase()

    /** "CL: Chilevision FHD ®" → "Chilevision". */
    fun clean(name: String): String =
        decorations.replace(quality.replace(prefix.replace(name, ""), ""), "")
            .replace(Regex("""\s{2,}"""), " ").trim().trim('-', '|', ':').trim().ifBlank { name.trim() }

    /** Clave para comparar: sin tildes, minúsculas, solo letras y números. */
    fun key(name: String): String =
        marks.replace(Normalizer.normalize(clean(name), Normalizer.Form.NFD), "").lowercase().filter { it.isLetterOrDigit() }

    /** Rango de calidad para elegir la mejor variante (FHD > HD > SD). */
    fun qualityRank(name: String): Int {
        val n = name.uppercase()
        return when {
            "4K" in n || "UHD" in n -> 4
            "FHD" in n || "1080" in n || "FULL HD" in n -> 3
            Regex("""\bHD\b""").containsMatchIn(n) || "720" in n -> 2
            Regex("""\bSD\b""").containsMatchIn(n) -> 0
            else -> 1
        }
    }

    fun qualityLabel(name: String): String = when (qualityRank(name)) { 4 -> "4K"; 3 -> "FHD"; 2 -> "HD"; 0 -> "SD"; else -> "Normal" }

    private val parens = Regex("""\([^)]*\)""")
    private val tld = Regex("""\.(cl|ar|mx|co|pe|es|us|uk|ca|au|br|ec|uy|py|bo|ve)$""", RegexOption.IGNORE_CASE)
    private val deCountry = Regex("""\b(de|del)\s+(chile|argentina|mexico|méxico|colombia|peru|perú|españa|espana)\b""", RegexOption.IGNORE_CASE)

    /** Formas sueltas de un nombre de guía: "Canal.Mega.(Chile).cl" → "Canal Mega", "Mega". */
    fun guideKeys(raw: String): List<String> {
        var s = tld.replace(raw.trim(), "")
        s = parens.replace(s, " ").replace('.', ' ').replace('_', ' ')
        s = deCountry.replace(s, " ").replace(Regex("""\s+"""), " ").trim()
        val noCanal = s.replace(Regex("""^canal\s+""", RegexOption.IGNORE_CASE), "")
        return listOf(raw, s, noCanal).map(::key).distinct().filter { it.length >= 3 && !it.all(Char::isDigit) }
    }
}

/**
 * Guías gratuitas XMLTV (epgshare01). Se bajan cada 6 horas y se guardan en caché.
 * Solo se conserva desde una hora atrás hasta 12 horas adelante, para no usar mucha memoria.
 */
object Epg {
    val feeds: Map<String, String> = linkedMapOf(
        "Chile" to "https://epgshare01.online/epgshare01/epg_ripper_CL1.xml.gz",
        "Argentina" to "https://epgshare01.online/epgshare01/epg_ripper_AR1.xml.gz",
        "México" to "https://epgshare01.online/epgshare01/epg_ripper_MX1.xml.gz",
        "Colombia" to "https://epgshare01.online/epgshare01/epg_ripper_CO1.xml.gz",
        "Perú" to "https://epgshare01.online/epgshare01/epg_ripper_PE1.xml.gz",
        "España" to "https://epgshare01.online/epgshare01/epg_ripper_ES1.xml.gz",
    )
    private val feedTld = mapOf("Chile" to "cl", "Argentina" to "ar", "México" to "mx", "Colombia" to "co", "Perú" to "pe", "España" to "es")

    /** Guía cargada: id de canal de la guía → programas; nombres → ids. */
    @Volatile private var programs: Map<String, List<Program>> = emptyMap()
    @Volatile private var byKey: Map<String, Set<String>> = emptyMap()
    @Volatile private var sortedKeys: List<String> = emptyList()
    val feedStatus = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun loaded() = programs.isNotEmpty()

    /** Baja (si hace falta) y lee las guías elegidas. Llamar desde IO. */
    fun load(selected: Set<String>, force: Boolean = false) {
        val progs = HashMap<String, MutableList<Program>>()
        val keys = HashMap<String, MutableSet<String>>()
        val now = System.currentTimeMillis()
        for (name in selected) {
            val url = feeds[name] ?: continue
            val cache = File(Config.cacheDir, "epg_$name.xml.gz")
            try {
                if (force || !cache.exists() || now - cache.lastModified() > 6 * 3600_000L) {
                    val bytes = Http.bytes(url) ?: error("sin respuesta")
                    cache.writeBytes(bytes)
                }
                var count = 0
                parse(cache, now - 3600_000L, now + 12 * 3600_000L,
                    onChannel = { id, names -> (names + id).flatMap(Names::guideKeys).forEach { keys.getOrPut(it) { HashSet() }.add(id) } },
                    onProgram = { id, p -> progs.getOrPut(id) { ArrayList() }.add(p); count++ })
                feedStatus[name] = "$count programas"
            } catch (e: Exception) {
                feedStatus[name] = "Error: ${e.message}"
            }
        }
        programs = progs.mapValues { (_, v) -> v.sortedBy { it.start } }
        byKey = keys
        sortedKeys = keys.keys.sorted()
    }

    private val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)

    private fun parse(file: File, from: Long, to: Long, onChannel: (String, List<String>) -> Unit, onProgram: (String, Program) -> Unit) {
        val factory = XMLInputFactory.newInstance().apply {
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
            setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
        }
        GZIPInputStream(file.inputStream().buffered()).use { input ->
            val r = factory.createXMLStreamReader(input, "UTF-8")
            var chanId: String? = null
            val names = ArrayList<String>()
            var progChannel: String? = null
            var progStart = 0L
            var progStop = 0L
            var title = ""
            while (r.hasNext()) {
                when (r.next()) {
                    XMLStreamConstants.START_ELEMENT -> when (r.localName) {
                        "channel" -> { chanId = r.getAttributeValue(null, "id"); names.clear() }
                        "display-name" -> if (chanId != null) names += r.elementText
                        "programme" -> {
                            progChannel = r.getAttributeValue(null, "channel")
                            progStart = time(r.getAttributeValue(null, "start"))
                            progStop = time(r.getAttributeValue(null, "stop"))
                            title = ""
                        }
                        "title" -> if (progChannel != null && title.isEmpty()) title = r.elementText
                    }
                    XMLStreamConstants.END_ELEMENT -> when (r.localName) {
                        "channel" -> { chanId?.let { onChannel(it, names.toList()) }; chanId = null }
                        "programme" -> {
                            val c = progChannel
                            if (c != null && progStop > from && progStart < to) onProgram(c, Program(title, progStart, progStop))
                            progChannel = null
                        }
                    }
                }
            }
            r.close()
        }
    }

    private fun time(s: String?): Long = runCatching { synchronized(fmt) { fmt.parse(s!!.trim()).time } }.getOrDefault(0L)

    /** Programas del canal según su nombre, o null si no hay guía para él. */
    fun programsFor(channelName: String): List<Program>? {
        if (programs.isEmpty()) return null
        val key = Names.key(channelName)
        if (key.length < 3) return null
        val region = Names.region(channelName)?.lowercase()
        val id = match(key, region) ?: return null
        return programs[id]
    }

    private fun match(key: String, region: String?): String? {
        fun pick(ids: Collection<String>): String? {
            val inRegion = if (region != null) ids.filter { it.lowercase().endsWith(".$region") } else emptyList()
            val pool = inRegion.ifEmpty { ids.toList() }
            return pool.distinct().singleOrNull() ?: pool.firstOrNull { programs.containsKey(it) }?.takeIf { pool.size <= 2 }
        }
        byKey[key]?.let { ids -> pick(ids)?.let { return it } }
        // La guía es un prefijo del canal ("chilevision" de "chilevisionfibra"), pero no si solo
        // sobran 1-2 caracteres ("canal13" vs "canal13c", "mega" vs "mega2"): esos son otros canales.
        for (len in key.length - 3 downTo 3) {
            val ids = byKey[key.substring(0, len)] ?: continue
            pick(ids)?.let { return it }
        }
        return null
    }

    fun feedFor(region: String?): String? = feedTld.entries.firstOrNull { it.value == region?.lowercase() }?.key
}
