/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Revisa si hay una versión oficial más nueva del instalador de Windows. */
object Updates {
    data class Release(val version: String, val url: String, val sha256: String = "")

    /** Archivo de versión en el hosting de MM IPTV (reemplaza la API de GitHub). */
    private const val LATEST = "https://mme.cl/version.json"

    fun check(): Release? = runCatching {
        val root = JSONObject(Http.get(LATEST))
        if (root.optBoolean("prerelease", false)) return null
        val tag = root.optString("version").removePrefix("v")
        if (tag.isBlank() || !isNewer(tag, Config.version)) return null
        val url = root.optString("msi")
        if (url.isBlank()) return null
        Release(tag, url, root.optString("msiSha256").lowercase())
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

    // ---------------- Actualizar con un clic ----------------

    /** Avance de la descarga, de 0 a 1; null si no se está actualizando. */
    var progreso by mutableStateOf<Float?>(null)
        private set
    var falla by mutableStateOf<String?>(null)
        private set

    private val programa: java.io.File? = System.getProperty("jpackage.app-path")?.let { java.io.File(it) }

    /**
     * Solo la app instalada en su carpeta normal se actualiza sola, y solo con el instalador oficial cuya
     * huella viene en el aviso. La portable, o una carpeta elegida a mano, siguen con la descarga de siempre.
     */
    fun puedeSola(r: Release): Boolean {
        val exe = programa?.takeIf { it.exists() } ?: return false
        val normal = System.getenv("LOCALAPPDATA")?.let { java.io.File(it, "MM IPTV") } ?: return false
        return exe.parentFile.path.equals(normal.path, ignoreCase = true) && r.url.startsWith(OFICIAL) && HUELLA.matches(r.sha256)
    }

    /** Baja el instalador, comprueba que sea el oficial, lo ejecuta y cierra la app; al terminar se abre la nueva. */
    suspend fun instalar(r: Release) {
        if (progreso != null) return
        progreso = 0f; falla = null
        try {
            val carpeta = java.io.File(Config.cacheDir, "actualizacion").also { it.deleteRecursively(); it.mkdirs() }
            val msi = java.io.File(carpeta, "MM-IPTV-Windows.msi")
            val huella = withContext(Dispatchers.IO) { bajar(r.url, msi) }
            if (huella != r.sha256) error("la descarga llegó incompleta")
            val exe = programa ?: error("no se encontró el programa")
            val guion = java.io.File(carpeta, "actualizar.cmd")
            // Espera a que la app se cierre, instala encima y la vuelve a abrir, haya resultado o no
            guion.writeText(
                listOf(
                    "@echo off", "chcp 65001 >nul", "title MM IPTV", "echo.", "echo   Actualizando MM IPTV. Se abre sola al terminar.",
                    "ping -n 4 127.0.0.1 >nul",
                    "msiexec /i \"%~dp0MM-IPTV-Windows.msi\" /passive /norestart",
                    "start \"\" \"${exe.path.replace("%", "%%")}\"", "exit",
                ).joinToString("\r\n"),
            )
            withContext(Dispatchers.IO) { ProcessBuilder("explorer.exe", guion.path).start() }
            kotlinx.coroutines.delay(1_500)
            kotlin.system.exitProcess(0)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            falla = "No se pudo actualizar: ${e.message}"
        } finally {
            progreso = null
        }
    }

    private fun bajar(url: String, destino: java.io.File): String {
        val suma = java.security.MessageDigest.getInstance("SHA-256")
        Http.client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { res ->
            if (!res.isSuccessful) error("el servidor respondió ${res.code}")
            val cuerpo = res.body ?: error("la descarga llegó vacía")
            val total = cuerpo.contentLength(); var van = 0L
            cuerpo.byteStream().use { de ->
                destino.outputStream().use { a ->
                    val b = ByteArray(256 * 1024)
                    while (true) {
                        val n = de.read(b); if (n < 0) break
                        a.write(b, 0, n); suma.update(b, 0, n); van += n
                        if (total > 0) progreso = (van.toFloat() / total).coerceIn(0f, 1f)
                    }
                }
            }
        }
        return suma.digest().joinToString("") { "%02x".format(it) }
    }

    private const val OFICIAL = "https://github.com/Mela1981/iptv-player-releases/releases/download/"
    private val HUELLA = Regex("[0-9a-f]{64}")
}
