/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import com.sun.jna.NativeLibrary
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import java.io.File

/**
 * Busca VLC: primero el que viene dentro del instalador (carpeta "vlc" de los recursos de la
 * app), y si no, uno instalado en el PC. Devuelve false si no hay ninguno.
 */
object Vlc {
    @Volatile private var found: Boolean? = null

    fun bundledDir(): File? {
        val res = System.getProperty("compose.application.resources.dir") ?: return null
        return File(res, "vlc").takeIf { File(it, "libvlc.dll").exists() }
    }

    fun ensure(): Boolean {
        found?.let { return it }
        // La búsqueda normal de vlcj solo mira VLC instalados en el PC: el incluido hay que indicárselo.
        val incluido = bundledDir()?.let { dir -> intentar { NativeDiscovery(Incluido(dir)).discover() } } ?: false
        val ok = incluido || intentar { NativeDiscovery().discover() }
        found = ok
        return ok
    }

    private fun intentar(buscar: () -> Boolean): Boolean = try { buscar() } catch (e: Throwable) { e.printStackTrace(); false }

    private class Incluido(private val dir: File) : NativeDiscoveryStrategy {
        override fun supported() = true
        override fun discover(): String = dir.absolutePath
        override fun onFound(path: String): Boolean {
            // libvlc.dll depende de libvlccore.dll: se carga antes, desde la misma carpeta
            NativeLibrary.addSearchPath("libvlccore", path)
            NativeLibrary.getInstance("libvlccore")
            return true
        }
        override fun onSetPluginPath(path: String) = true
    }
}
