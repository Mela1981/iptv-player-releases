/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

/** Tipo de lista del usuario. */
enum class SourceType { XTREAM, M3U }

/** Una lista (proveedor). */
data class SourceConfig(
    val type: SourceType,
    val server: String,
    val username: String = "",
    val password: String = "",
    val name: String = "",
    val enabled: Boolean = true,
    val id: String = newId(),
) {
    val label: String get() = name.ifBlank { server.substringAfter("//").substringBefore('/') }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("type", type.name).put("server", server).put("username", username)
        .put("password", password).put("name", name).put("enabled", enabled)

    companion object {
        fun newId(): String = java.lang.Long.toHexString(SecureRandom().nextLong() and Long.MAX_VALUE).take(8)
        fun fromJson(s: JSONObject) = SourceConfig(
            type = runCatching { SourceType.valueOf(s.optString("type")) }.getOrDefault(SourceType.XTREAM),
            server = s.optString("server"),
            username = s.optString("username"),
            password = s.optString("password"),
            name = s.optString("name"),
            enabled = s.optBoolean("enabled", true),
            id = s.optString("id").ifBlank { newId() },
        )
    }
}

data class Profile(val id: String, val name: String, val pin: String = "")

/** Tipos de contenido para categorías ocultas/ordenadas. */
enum class Kind { LIVE, MOVIES, SERIES }

/**
 * Ajustes guardados en %APPDATA%\MM IPTV\config.json.
 * Lo que es de cada perfil (favoritos, historial, posiciones) va en "profiles_data".
 */
object Config {
    private val dir: File = run {
        val base = System.getenv("APPDATA")?.let(::File) ?: File(System.getProperty("user.home"), ".config")
        File(base, "MM IPTV").also { it.mkdirs() }
    }
    private val file = File(dir, "config.json")
    private var root: JSONObject = runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }

    val version: String = System.getProperty("mm.version") ?: "1.0.0"
    val cacheDir: File get() = File(dir, "cache").also { it.mkdirs() }

    init { migrate() }

    @Synchronized
    private fun save() {
        runCatching {
            val tmp = File(dir, "config.json.tmp")
            tmp.writeText(root.toString(2))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    /** De la versión anterior (una sola lista, favoritos globales) a la nueva. */
    private fun migrate() {
        root.optJSONObject("source")?.let { old ->
            if (!root.has("sources")) root.put("sources", JSONArray().put(SourceConfig.fromJson(old).toJson()))
            root.remove("source")
        }
        if (!root.has("profiles")) {
            root.put("profiles", JSONArray().put(JSONObject().put("id", "p1").put("name", "Principal").put("pin", "")))
            root.put("currentProfile", "p1")
        }
        root.optJSONArray("favorites")?.let { fav -> profileData().put("favorites", fav); root.remove("favorites") }
        root.optJSONObject("resume")?.let { r -> profileData().put("resume", r); root.remove("resume") }
        save()
    }

    // ---------------- Valores sueltos ----------------

    fun str(key: String, def: String = "") = root.optString(key, def).ifBlank { def }
    fun setStr(key: String, v: String) { root.put(key, v); save() }
    fun bool(key: String, def: Boolean = false) = if (root.has(key)) root.optBoolean(key, def) else def
    fun setBool(key: String, v: Boolean) { root.put(key, v); save() }
    fun int(key: String, def: Int) = if (root.has(key)) root.optInt(key, def) else def
    fun setInt(key: String, v: Int) { root.put(key, v); save() }

    fun stringSet(key: String, obj: JSONObject = root): Set<String> =
        obj.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()

    private fun putSet(key: String, v: Collection<String>, obj: JSONObject = root) { obj.put(key, JSONArray(v.toList())); save() }

    // ---------------- Equipo ----------------

    /** ID del equipo con forma de MAC ("02:54:77:BF:29:DD"), igual que en la app Android. */
    val deviceId: String
        get() {
            root.optString("deviceId").takeIf { it.isNotBlank() }?.let { return it }
            val b = ByteArray(6).also { SecureRandom().nextBytes(it) }
            b[0] = 0x02
            val id = b.joinToString(":") { "%02X".format(it) }
            root.put("deviceId", id); save()
            return id
        }

    // ---------------- Proveedores ----------------

    var sources: List<SourceConfig>
        get() = root.optJSONArray("sources")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map(SourceConfig::fromJson) } ?: emptyList()
        set(value) { root.put("sources", JSONArray(value.map { it.toJson() })); save() }

    // ---------------- Perfiles ----------------

    var profiles: List<Profile>
        get() = root.optJSONArray("profiles")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Profile(it.optString("id"), it.optString("name"), it.optString("pin")) }
        } ?: emptyList()
        set(value) {
            root.put("profiles", JSONArray(value.map { JSONObject().put("id", it.id).put("name", it.name).put("pin", it.pin) }))
            save()
        }

    var currentProfile: String
        get() = root.optString("currentProfile").ifBlank { profiles.firstOrNull()?.id ?: "p1" }
        set(value) { root.put("currentProfile", value); save() }

    private fun profileData(id: String = currentProfile): JSONObject {
        val all = root.optJSONObject("profiles_data") ?: JSONObject().also { root.put("profiles_data", it) }
        return all.optJSONObject(id) ?: JSONObject().also { all.put(id, it) }
    }

    fun deleteProfileData(id: String) { root.optJSONObject("profiles_data")?.remove(id); save() }

    // Favoritos e historial del perfil actual
    var favorites: Set<String>
        get() = stringSet("favorites", profileData())
        set(value) = putSet("favorites", value, profileData())
    var favoriteMovies: Set<String>
        get() = stringSet("favMovies", profileData())
        set(value) = putSet("favMovies", value, profileData())
    var favoriteSeries: Set<String>
        get() = stringSet("favSeries", profileData())
        set(value) = putSet("favSeries", value, profileData())

    /** Historial "Mi vista": lo último que se vio (más reciente primero). */
    fun history(): List<JSONObject> = profileData().optJSONArray("history")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } ?: emptyList()
    fun addHistory(entry: JSONObject) {
        val key = entry.optString("key")
        val list = listOf(entry.put("at", System.currentTimeMillis())) + history().filter { it.optString("key") != key }
        profileData().put("history", JSONArray(list.take(60))); save()
    }
    fun clearHistory() { profileData().remove("history"); save() }

    var lastChannel: String
        get() = profileData().optString("lastChannel")
        set(value) { profileData().put("lastChannel", value); save() }

    /** Posición guardada de películas y episodios (id → milisegundos). */
    fun resumePosition(id: String): Long = profileData().optJSONObject("resume")?.optLong(id, 0L) ?: 0L
    fun saveResume(id: String, ms: Long) {
        val p = profileData()
        val r = p.optJSONObject("resume") ?: JSONObject().also { p.put("resume", it) }
        if (ms <= 0) r.remove(id) else r.put(id, ms)
        save()
    }

    // ---------------- Canales y categorías ----------------

    var hiddenChannels: Set<String>
        get() = stringSet("hiddenChannels")
        set(value) = putSet("hiddenChannels", value)

    fun hiddenCategories(kind: Kind): Set<String> = stringSet("hiddenCats_${kind.name}")
    fun setHiddenCategories(kind: Kind, v: Set<String>) = putSet("hiddenCats_${kind.name}", v)
    fun categoryOrder(kind: Kind): List<String> = root.optJSONArray("catOrder_${kind.name}")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
    fun setCategoryOrder(kind: Kind, v: List<String>) { root.put("catOrder_${kind.name}", JSONArray(v)); save() }

    // ---------------- Control parental ----------------

    var parentalPin: String
        get() = str("parentalPin")
        set(value) = setStr("parentalPin", value)
    var lockedCategories: Set<String>
        get() = stringSet("lockedCats")
        set(value) = putSet("lockedCats", value)

    // ---------------- Guía ----------------

    var epgFeeds: Set<String>
        get() = if (root.has("epgFeeds")) stringSet("epgFeeds") else setOf("Chile")
        set(value) = putSet("epgFeeds", value)

    // ---------------- Atajos de ajustes ----------------

    var liveFormat: String
        get() = str("liveFormat", "ts")
        set(value) = setStr("liveFormat", value)
    var volume: Int
        get() = int("volume", 100)
        set(value) = setInt("volume", value)
}
