/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64

data class Category(val id: String, val name: String, val sourceId: String = "")

data class Channel(
    val id: String,
    val number: Int,
    val name: String,
    val logo: String?,
    val categoryId: String,
    val url: String,
    val sourceId: String = "",
    val streamId: String = "",
    /** En modo "unida": las otras calidades del mismo canal (FHD, HD, SD…). */
    val variants: List<Channel> = emptyList(),
    /** Nombre a mostrar (limpio en modo unida, tal cual en modo original). */
    val display: String = name,
)

data class Movie(
    val id: String,
    val rawId: String,
    val name: String,
    val poster: String?,
    val categoryId: String,
    val added: Long,
    val rating: String,
    val url: String,
)

data class Series(
    val id: String,
    val rawId: String,
    val name: String,
    val cover: String?,
    val categoryId: String,
    val modified: Long,
    val plot: String,
    val rating: String,
    val backdrop: String? = null,
    val genre: String = "",
    val year: String = "",
)

data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val image: String?,
    val plot: String,
    val url: String,
)

data class Program(val title: String, val start: Long, val end: Long)

data class AccountInfo(val expiresMillis: Long, val maxConnections: String)

/**
 * Acceso a la lista del usuario (Xtream Codes o M3U).
 * Todas las funciones hacen red: llamarlas desde un hilo de IO.
 * Con [guardado], las listas salen de la copia que quedó en el PC, sin usar internet.
 */
class Catalog(private val src: SourceConfig, private val guardado: Boolean = false) {

    private val base: String = src.server.trim().trimEnd('/').let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun api(action: String? = null, extra: String = ""): String =
        "$base/player_api.php?username=${enc(src.username)}&password=${enc(src.password)}" +
            (action?.let { "&action=$it" } ?: "") + extra
    private val sid = src.id
    private fun cid(raw: String) = "$sid:$raw"

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    /** Una lista del proveedor; cada vez que llega completa se guarda. Vacía si no respondió. */
    private fun lista(action: String): JSONArray {
        fun leer(t: String?) = t?.let { runCatching { JSONArray(it) }.getOrNull() } ?: JSONArray()
        if (guardado) return leer(ListCache.leer(src, action))
        val texto = runCatching { Http.get(api(action)) }.getOrNull()
        return leer(texto).also { if (it.length() > 0) ListCache.guardar(src, action, texto!!) }
    }

    val isXtream get() = src.type == SourceType.XTREAM

    fun account(): AccountInfo? {
        if (!isXtream) return null
        val info = JSONObject(Http.get(api())).optJSONObject("user_info") ?: error("Respuesta inválida del servidor")
        if (info.optInt("auth", 0) != 1) error("Usuario o contraseña incorrectos")
        val exp = info.optString("exp_date").toLongOrNull()?.times(1000) ?: 0L
        return AccountInfo(exp, info.optString("max_connections"))
    }

    // ---------------- TV en vivo ----------------

    fun liveCategories(): List<Category> =
        if (isXtream) lista("get_live_categories").objects().map { Category(cid(it.optString("category_id")), it.optString("category_name"), sid) }
        else m3u().map { it.categoryId }.distinct().map { Category(it, it.removePrefix("$sid:"), sid) }

    fun liveChannels(): List<Channel> {
        if (!isXtream) return m3u()
        val ext = Config.liveFormat
        return lista("get_live_streams").objects().mapIndexed { i, s ->
            val id = s.optString("stream_id")
            Channel(
                id = cid(id),
                number = s.optInt("num", i + 1),
                name = s.optString("name").ifBlank { "Canal $id" }.trim(),
                logo = s.optString("stream_icon").takeIf { it.startsWith("http") },
                categoryId = cid(s.optString("category_id")),
                url = "$base/live/${enc(src.username)}/${enc(src.password)}/$id.$ext",
                sourceId = sid,
                streamId = id,
            )
        }
    }

    /** Programa actual y siguiente de un canal (guía corta del proveedor). */
    fun shortEpg(channelId: String): List<Program> {
        if (!isXtream) return emptyList()
        val root = runCatching { JSONObject(Http.get(api("get_short_epg", "&stream_id=${enc(channelId)}&limit=4"))) }.getOrNull()
            ?: return emptyList()
        val list = root.optJSONArray("epg_listings") ?: return emptyList()
        val now = System.currentTimeMillis()
        return list.objects().map { e ->
            Program(
                title = b64(e.optString("title")),
                start = e.optLong("start_timestamp") * 1000,
                end = e.optLong("stop_timestamp") * 1000,
            )
        }.filter { it.end > now }.sortedBy { it.start }
    }

    private fun b64(s: String): String =
        runCatching { String(Base64.getMimeDecoder().decode(s), Charsets.UTF_8) }.getOrDefault(s).trim()

    // ---------------- Películas ----------------

    fun movieCategories(): List<Category> =
        if (!isXtream) emptyList()
        else lista("get_vod_categories").objects().map { Category(cid(it.optString("category_id")), it.optString("category_name"), sid) }

    fun movies(): List<Movie> {
        if (!isXtream) return emptyList()
        return lista("get_vod_streams").objects().map { m ->
            val id = m.optString("stream_id")
            val ext = m.optString("container_extension").ifBlank { "mp4" }
            Movie(
                id = cid(id),
                rawId = id,
                name = m.optString("name").ifBlank { "Película $id" }.trim(),
                poster = m.optString("stream_icon").takeIf { it.startsWith("http") },
                categoryId = cid(m.optString("category_id")),
                added = m.optString("added").toLongOrNull() ?: 0L,
                rating = m.optString("rating"),
                url = "$base/movie/${enc(src.username)}/${enc(src.password)}/$id.$ext",
            )
        }
    }

    /** Las listas mandan la imagen ancha como texto o como arreglo, y a veces vacía. */
    fun primeraImagen(v: Any?): String? = when (v) {
        is JSONArray -> (0 until v.length()).map { v.optString(it) }
        is String -> listOf(v)
        else -> emptyList()
    }.firstOrNull { it.startsWith("http") }

    /** Datos completos de una serie. */
    fun seriesInfo(id: String): JSONObject? =
        runCatching { JSONObject(Http.get(api("get_series_info", "&series_id=${enc(id)}"))).optJSONObject("info") }.getOrNull()

    /** Sinopsis y datos de una película. */
    fun movieInfo(id: String): JSONObject? =
        runCatching { JSONObject(Http.get(api("get_vod_info", "&vod_id=${enc(id)}"))).optJSONObject("info") }.getOrNull()

    // ---------------- Series ----------------

    fun seriesCategories(): List<Category> =
        if (!isXtream) emptyList()
        else lista("get_series_categories").objects().map { Category(cid(it.optString("category_id")), it.optString("category_name"), sid) }

    fun series(): List<Series> {
        if (!isXtream) return emptyList()
        return lista("get_series").objects().map { s ->
            Series(
                id = cid(s.optString("series_id")),
                rawId = s.optString("series_id"),
                name = s.optString("name").trim(),
                cover = s.optString("cover").takeIf { it.startsWith("http") },
                categoryId = cid(s.optString("category_id")),
                modified = s.optString("last_modified").toLongOrNull() ?: 0L,
                plot = s.optString("plot"),
                rating = s.optString("rating"),
                backdrop = primeraImagen(s.opt("backdrop_path")),
                genre = s.optString("genre").takeIf { it != "null" }.orEmpty(),
                year = (s.optString("releaseDate").ifBlank { s.optString("release_date") }).take(4).filter(Char::isDigit),
            )
        }
    }

    fun episodes(seriesId: String): List<Episode> {
        val root = runCatching { JSONObject(Http.get(api("get_series_info", "&series_id=${enc(seriesId)}"))) }.getOrNull()
            ?: return emptyList()
        val eps = root.optJSONObject("episodes") ?: return emptyList()
        val out = mutableListOf<Episode>()
        for (key in eps.keys()) {
            val season = key.toIntOrNull() ?: 0
            val list = eps.optJSONArray(key) ?: continue
            for (e in list.objects()) {
                val id = e.optString("id")
                val ext = e.optString("container_extension").ifBlank { "mp4" }
                val info = e.optJSONObject("info")
                out += Episode(
                    id = id,
                    season = e.optInt("season", season),
                    number = e.optInt("episode_num", out.size + 1),
                    title = e.optString("title").ifBlank { "Episodio ${e.optInt("episode_num")}" },
                    image = info?.optString("movie_image")?.takeIf { it.startsWith("http") },
                    plot = info?.optString("plot").orEmpty(),
                    url = "$base/series/${enc(src.username)}/${enc(src.password)}/$id.$ext",
                )
            }
        }
        return out.sortedWith(compareBy({ it.season }, { it.number }))
    }

    // ---------------- M3U ----------------

    private var m3uCache: List<Channel>? = null

    private fun m3u(): List<Channel> {
        m3uCache?.let { return it }
        val text = if (guardado) ListCache.leer(src, "m3u") ?: return emptyList()
            else Http.get(src.server).also { if (it.contains("#EXTINF", ignoreCase = true)) ListCache.guardar(src, "m3u", it) }
        val out = mutableListOf<Channel>()
        var pendingName = ""
        var pendingLogo: String? = null
        var pendingGroup = "Sin categoría"
        val attr = Regex("""([a-zA-Z0-9-]+)="([^"]*)"""")
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    pendingName = line.substringAfterLast(',').trim()
                    pendingLogo = attrs["tvg-logo"]?.takeIf { it.startsWith("http") }
                    pendingGroup = attrs["group-title"]?.ifBlank { null } ?: "Sin categoría"
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val n = out.size + 1
                    out += Channel(cid("m$n"), n, pendingName.ifBlank { "Canal $n" }, pendingLogo, cid(pendingGroup), line, sourceId = sid, streamId = "m$n")
                    pendingName = ""; pendingLogo = null; pendingGroup = "Sin categoría"
                }
            }
        }
        m3uCache = out
        return out
    }
}
