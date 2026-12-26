/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import org.json.JSONObject

/** Revisa si hay una versión oficial más nueva del instalador de Windows. */
object Updates {
    data class Release(val version: String, val url: String)

    /** Archivo de versión en el hosting de MM IPTV (reemplaza la API de GitHub). */
    private const val LATEST = "https://mme.cl/version.json"

    fun check(): Release? = runCatching {
        val root = JSONObject(Http.get(LATEST))
        if (root.optBoolean("prerelease", false)) return null
        val tag = root.optString("version").removePrefix("v")
        if (tag.isBlank() || !isNewer(tag, Config.version)) return null
        val url = root.optString("msi")
        if (url.isBlank()) return null
        Release(tag, url)
    }.getOrNull()

    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun openInBrowser(url: String) {
        runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) }
    }
}
