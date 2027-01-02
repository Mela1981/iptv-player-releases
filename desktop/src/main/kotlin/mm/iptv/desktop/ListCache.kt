/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * La última lista que entregó cada proveedor, guardada en el PC.
 * Con ella la app abre al instante y sigue mostrando los canales cuando el proveedor no responde.
 */
object ListCache {
    private val dir: File get() = File(Config.cacheDir, "listas").also { it.mkdirs() }

    /** Si cambian los datos de la lista, lo guardado de la anterior ya no sirve. */
    private fun huella(src: SourceConfig) = MessageDigest.getInstance("SHA-256")
        .digest("${src.server}\n${src.username}\n${src.password}".toByteArray())
        .take(6).joinToString("") { "%02x".format(it) }

    private fun limpio(s: String) = s.filter { it.isLetterOrDigit() || it == '_' }
    private fun archivo(src: SourceConfig, que: String) = File(dir, "${limpio(src.id)}-$que-${huella(src)}.gz")

    fun guardar(src: SourceConfig, que: String, texto: String) {
        runCatching {
            val f = archivo(src, que)
            val tmp = File.createTempFile("lista", ".tmp", dir)
            try {
                GZIPOutputStream(tmp.outputStream()).bufferedWriter().use { it.write(texto) }
                java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } finally { tmp.delete() }
            dir.listFiles { x -> x.name.startsWith("${limpio(src.id)}-$que-") && x != f }?.forEach { it.delete() }
        }
    }

    fun leer(src: SourceConfig, que: String): String? = runCatching {
        archivo(src, que).takeIf { it.exists() }?.let { f -> GZIPInputStream(f.inputStream()).bufferedReader().use { it.readText() } }
    }.getOrNull()

    /** Borra lo guardado de los proveedores que ya no están. */
    fun conservar(ids: Collection<String>) {
        val quedan = ids.map { limpio(it) }.toSet()
        runCatching { dir.listFiles()?.filter { it.name.substringBefore('-') !in quedan }?.forEach { it.delete() } }
    }
}
