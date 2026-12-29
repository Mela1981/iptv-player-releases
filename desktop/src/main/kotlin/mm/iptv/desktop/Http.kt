/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** GET de texto. Lanza excepción si falla (llamar desde un hilo de IO). */
    fun get(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", "MM IPTV/${Config.version} (Windows)").build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("El servidor respondió ${r.code}")
            return r.body?.string().orEmpty()
        }
    }

    private val imagenes = client.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    /** Una imagen: null si el servidor dice que no existe. Un corte de red lanza excepción, y se puede volver a pedir. */
    fun imagen(url: String): ByteArray? {
        val req = Request.Builder().url(url).header("User-Agent", "MM IPTV/${Config.version} (Windows)").build()
        fun pedir() = imagenes.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
        val inicio = System.currentTimeMillis()
        return try { pedir() } catch (e: java.io.IOException) { if (System.currentTimeMillis() - inicio < 2_000) pedir() else throw e }
    }

    fun bytes(url: String): ByteArray? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", "MM IPTV/${Config.version} (Windows)").build()
        client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
    }.getOrNull()
}
