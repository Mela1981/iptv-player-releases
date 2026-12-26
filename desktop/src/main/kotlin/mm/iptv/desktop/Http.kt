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

    fun bytes(url: String): ByteArray? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", "MM IPTV/${Config.version} (Windows)").build()
        client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
    }.getOrNull()
}
