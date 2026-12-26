/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import com.sun.jna.NativeLibrary
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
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
        val ok = runCatching {
            bundledDir()?.let { dir ->
                NativeLibrary.addSearchPath("libvlc", dir.absolutePath)
                NativeLibrary.addSearchPath("libvlccore", dir.absolutePath)
            }
            NativeDiscovery().discover()
        }.getOrDefault(false)
        found = ok
        return ok
    }
}
