/*
 * This file is part of MM IPTV, based on OpenTV.
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.pairing

/**
 * Lee lo que la persona pega, tal como se lo mandó su proveedor: un enlace completo, el mensaje
 * entero con servidor, usuario y contraseña, o solo la dirección de una lista M3U.
 *
 * Función pura: no toca la red. Devuelve null cuando no hay datos suficientes.
 */
object PegarLista {
    enum class Tipo { XTREAM, M3U, STALKER }

    data class Datos(
        val tipo: Tipo,
        val url: String,
        val usuario: String = "",
        val clave: String = "",
        val mac: String = "",
        val guia: String = "",
    )

    private val PHP = "(?:get|player_api|panel_api|xmltv)\\.php"
    private val ENLACE = Regex("(?i)https?://[^\\s<>\"']+|[a-z0-9.-]+(?::\\d+)?/(?:[^\\s<>\"']*/)?$PHP\\?[^\\s<>\"']+")
    private val MAC = Regex("(?i)\\b[0-9a-f]{2}(?:[:-][0-9a-f]{2}){5}\\b")

    fun leer(texto: String): Datos? {
        val t = texto.replace("&amp;", "&").replace('\u00A0', ' ').replace(Regex("[\u200B-\u200D\uFEFF]"), "").trim()
        if (t.isEmpty()) return null
        val enlaces = ENLACE.findAll(t).map { limpiar(it.value) }.toList()

        // 1. Un enlace que ya trae usuario y contraseña.
        for (e in enlaces) {
            val corte = Regex("(?i)/$PHP").find(e) ?: continue
            val q = parametros(e)
            val u = q["username"].orEmpty()
            val p = q["password"].orEmpty()
            if (u.isNotEmpty() && p.isNotEmpty()) return Datos(Tipo.XTREAM, conEsquema(e.substring(0, corte.range.first)), u, p)
        }

        // 2. El mensaje con cada dato en su línea.
        val usuario = etiqueta(t, "usuario|username|user|login")
        val clave = etiqueta(t, "contraseña|contrasena|password|pass|clave|pwd")
        val puerto = etiqueta(t, "puerto|port").takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val base = etiqueta(t, "servidor|server|host|portal|dns|dirección|direccion|url").takeIf { it.contains('.') }
            ?: enlaces.firstOrNull { !esGuia(it) }
        val servidor = base?.let { conEsquema(limpiar(it)).trimEnd('/') }?.let {
            if (puerto != null && !Regex("(?i)^https?://[^/]*:\\d+").containsMatchIn(it) && it.count { c -> c == '/' } == 2) "$it:$puerto" else it
        }
        val guia = enlaces.firstOrNull { esGuia(it) }.orEmpty()
        if (servidor != null && usuario.isNotEmpty() && clave.isNotEmpty()) {
            return Datos(Tipo.XTREAM, servidor.replace(Regex("(?i)/$PHP.*$"), ""), usuario, clave, guia = guia)
        }
        val mac = MAC.find(t)?.value?.replace('-', ':')?.uppercase()
        if (servidor != null && mac != null) return Datos(Tipo.STALKER, servidor, mac = mac, guia = guia)

        // 3. Solo una dirección de lista. Un servidor suelto, sin ruta, no alcanza.
        val lista = enlaces.firstOrNull { !esGuia(it) && it.startsWith("http", true) && it.substringAfter("://").trimEnd('/').contains('/') }
            ?: return null
        if (usuario.isNotEmpty() || clave.isNotEmpty()) return null
        return Datos(Tipo.M3U, lista, guia = guia)
    }

    private fun esGuia(u: String): Boolean {
        val ruta = u.substringBefore('?').lowercase()
        return ruta.endsWith("/xmltv.php") || ruta.endsWith(".xml") || ruta.endsWith(".xml.gz") || ruta.endsWith(".xmltv")
    }

    private fun conEsquema(u: String) = if (u.contains("://")) u else "http://$u"

    /** Quita la puntuación que rodea al enlace dentro de un mensaje. */
    private fun limpiar(u: String): String {
        val v = u.trim('*', '`').trimEnd(',', ';', ')', ']', '>')
        return if (v.contains("password=", true)) v else v.trimEnd('.')
    }

    private fun parametros(u: String): Map<String, String> =
        u.substringAfter('?', "").split('&').mapNotNull { par ->
            val k = par.substringBefore('=').lowercase()
            if (k.isEmpty() || !par.contains('=')) null
            else k to runCatching { java.net.URLDecoder.decode(par.substringAfter('=').replace("+", "%2B"), "UTF-8") }.getOrDefault(par.substringAfter('='))
        }.toMap()

    private fun etiqueta(t: String, nombres: String): String {
        val m = Regex("(?imu)(?:^|[\\s,;|•*_-])(?:$nombres)[ \\t]*\\*?[ \\t]*(?:[:=]|->)[ \\t]*\\*?[ \\t]*\\n?[ \\t]*([^\\s,;|]+)").find(t) ?: return ""
        val v = m.groupValues[1].trim('*', '`')
        return if (v.endsWith(':')) "" else v
    }
}
