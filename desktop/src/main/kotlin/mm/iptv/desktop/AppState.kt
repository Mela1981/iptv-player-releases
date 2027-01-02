/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Pestañas, en el mismo orden que la app Android. */
enum class Tab(val label: String) {
    HOME("Inicio"), LIVE("TV en vivo"), MY_VIEW("Mi historial"), MOVIES("Películas"), SERIES("Series"), LIBRARY("Biblioteca"),
    SEARCH("Buscar"), SETTINGS("Ajustes"),
}

/** Lo que se está reproduciendo. [queue] permite cambiar de canal con las flechas. */
data class PlayRequest(
    val title: String,
    val url: String,
    val isLive: Boolean,
    val resumeId: String? = null,
    val queue: List<Channel> = emptyList(),
    val channelId: String? = null,
    val logo: String? = null,
)

sealed interface Ficha {
    data class Pelicula(val movie: Movie) : Ficha
    data class Serie(val series: Series) : Ficha
}

private val NACIONALES = listOf("tvn", "mega", "chilevision", "canal13", "13", "lared", "tvmas", "tv", "24horas", "cnnchile", "13c", "tntsports", "tvchile")

class AppState {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var sources by mutableStateOf(Config.sources)
        private set
    val hasSources get() = sources.isNotEmpty()
    var tab by mutableStateOf(Tab.HOME)
    /** Abrir Ajustes directamente en Licencia. */
    var abrirLicencia by mutableStateOf(false)
    var playing by mutableStateOf<PlayRequest?>(null)
    /** Película o serie abierta: su ficha se muestra encima de la sección, que conserva su posición. */
    var ficha by mutableStateOf<Ficha?>(null)
    var fullscreen by mutableStateOf(false)
    var status by mutableStateOf<String?>(null)
    var blockedMessage by mutableStateOf<String?>(null)
    var updateAvailable by mutableStateOf<Updates.Release?>(null)
    var profileId by mutableStateOf(Config.currentProfile)
        private set
    var showProfilePicker by mutableStateOf(Config.profiles.size > 1 || Config.profiles.any { it.pin.isNotBlank() })
    /** Cambia cada vez que se toca algo de los ajustes: las listas se vuelven a filtrar. */
    var settingsVersion by mutableIntStateOf(0)
        private set

    var accounts by mutableStateOf<Map<String, AccountInfo?>>(emptyMap())
    private var rawCategories by mutableStateOf<List<Category>>(emptyList())
    private var rawChannels by mutableStateOf<List<Channel>>(emptyList())
    var movieCategoriesRaw by mutableStateOf<List<Category>>(emptyList())
    var movies by mutableStateOf<List<Movie>>(emptyList())
    var seriesCategoriesRaw by mutableStateOf<List<Category>>(emptyList())
    var series by mutableStateOf<List<Series>>(emptyList())
    var loadingLive by mutableStateOf(false)
    var loadingVod by mutableStateOf(false)
    var favorites by mutableStateOf(Config.favorites)
    var favoriteMovies by mutableStateOf(Config.favoriteMovies)
    var favoriteSeries by mutableStateOf(Config.favoriteSeries)
    var history by mutableStateOf(Config.history())
    var epgVersion by mutableIntStateOf(0)
        private set
    /** Categorías bloqueadas que ya se desbloquearon con el PIN en esta sesión. */
    var unlocked by mutableStateOf<Set<String>>(emptySet())

    /** Guía corta del proveedor por canal: id → programas. */
    val shortEpg = mutableStateMapOf<String, List<Program>>()
    private val epgRequested = HashSet<String>()
    private val epgGate = Semaphore(4)

    val enabledSources get() = sources.filter { it.enabled }
    fun catalogFor(sourceId: String): Catalog? = sources.firstOrNull { it.id == sourceId }?.let(::Catalog)
    val anyXtream get() = enabledSources.any { it.type == SourceType.XTREAM }

    // ---------------- Listas filtradas ----------------

    val mergedMode get() = Config.str("playlistMode", "merged") != "original"

    private var chCacheRaw: List<Channel>? = null
    private var chCacheVersion = -1
    private var chCache: List<Channel> = emptyList()

    /** Canales a mostrar: sin ocultos, y en modo "unida" con las calidades juntas. Se recalcula solo si algo cambió. */
    val channels: List<Channel>
        get() {
            val v = settingsVersion
            val raw = rawChannels
            if (raw === chCacheRaw && v == chCacheVersion) return chCache
            val hidden = Config.hiddenChannels
            val hiddenCats = Config.hiddenCategories(Kind.LIVE)
            val adult = adultCategoryIds()
            val visible = raw.filter { it.id !in hidden && it.categoryId !in hiddenCats && it.categoryId !in adult }
            val result = if (!mergedMode) visible else {
                val groups = LinkedHashMap<String, MutableList<Channel>>()
                for (c in visible) groups.getOrPut(c.sourceId + "|" + c.categoryId + "|" + Names.key(c.name).ifBlank { c.id }) { ArrayList() }.add(c)
                groups.values.map { list ->
                    val best = list.maxByOrNull { Names.qualityRank(it.name) } ?: list.first()
                    best.copy(display = Names.clean(best.name), variants = list.sortedByDescending { Names.qualityRank(it.name) }, number = list.first().number)
                }
            }
            chCacheRaw = raw; chCacheVersion = v; chCache = result
            return result
        }

    /** Todos los canales tal como vienen (incluye ocultos), para Ajustes → Canales. */
    fun rawChannelList(): List<Channel> = rawChannels

    fun liveCategories(): List<Category> = ordered(Kind.LIVE, rawCategories)
    fun movieCategories(): List<Category> = ordered(Kind.MOVIES, movieCategoriesRaw)
    fun seriesCategories(): List<Category> = ordered(Kind.SERIES, seriesCategoriesRaw)
    fun allCategories(kind: Kind): List<Category> = when (kind) { Kind.LIVE -> rawCategories; Kind.MOVIES -> movieCategoriesRaw; Kind.SERIES -> seriesCategoriesRaw }

    private fun ordered(kind: Kind, list: List<Category>): List<Category> {
        settingsVersion
        val hidden = Config.hiddenCategories(kind)
        val order = Config.categoryOrder(kind).withIndex().associate { it.value to it.index }
        val adult = adultCategoryIds()
        return list.filter { it.id !in hidden && it.id !in adult }
            .withIndex().sortedBy { (i, c) -> order[c.id] ?: (100_000 + i) }.map { it.value }
    }

    val visibleMovies: List<Movie> get() {
        settingsVersion
        val hidden = Config.hiddenCategories(Kind.MOVIES)
        val adult = adultCategoryIds()
        return movies.filter { it.categoryId !in hidden && it.categoryId !in adult }
    }
    val visibleSeries: List<Series> get() {
        settingsVersion
        val hidden = Config.hiddenCategories(Kind.SERIES)
        val adult = adultCategoryIds()
        return series.filter { it.categoryId !in hidden && it.categoryId !in adult }
    }

    /** Categorías con contenido para adultos o bloqueadas: nunca aparecen en el Inicio. */
    private fun reservadas(cats: List<Category>) =
        cats.filter { adultWords.containsMatchIn(it.name) || isLocked(it.id) }.map { it.id }.toSet()

    val homeMovies: List<Movie> get() { val no = reservadas(movieCategoriesRaw); return visibleMovies.filter { it.categoryId !in no }.sortedByDescending { it.added } }
    val homeSeries: List<Series> get() { val no = reservadas(seriesCategoriesRaw); return visibleSeries.filter { it.categoryId !in no }.sortedByDescending { it.modified } }
    /** Canales de las categorías de Chile, los nacionales primero. */
    val chileanChannels: List<Channel> get() {
        val no = reservadas(rawCategories)
        val cl = liveCategories().filter { it.name.contains("chile", ignoreCase = true) && it.id !in no }.map { it.id }.toSet()
        return channels.filter { it.categoryId in cl }.distinctBy { Names.key(it.display) }
            .sortedBy { c -> NACIONALES.indexOf(Names.key(c.display)).let { if (it < 0) NACIONALES.size else it } }
    }

    // ---------------- Control parental ----------------

    private val adultWords = Regex("""\b(adult|adultos|xxx|\+18|18\+|porn|hot)\b""", RegexOption.IGNORE_CASE)

    /** Con "ocultar adultos" activo, las categorías para adultos no aparecen en ninguna parte. */
    private fun adultCategoryIds(): Set<String> {
        if (!Config.bool("hideAdult", false)) return emptySet()
        return (rawCategories + movieCategoriesRaw + seriesCategoriesRaw).filter { adultWords.containsMatchIn(it.name) }.map { it.id }.toSet()
    }

    fun isLocked(categoryId: String): Boolean =
        Config.parentalPin.isNotBlank() && categoryId in Config.lockedCategories && categoryId !in unlocked

    // ---------------- Arranque ----------------

    fun start() {
        scope.launch {
            Licencia.revisar(alAbrir = true)
            // Por si el programa queda abierto varios días
            while (true) { kotlinx.coroutines.delay(12 * 3_600_000L); Licencia.revisar() }
        }
        if (hasSources) refreshLive()
        loadEpg(false)
        scope.launch { updateAvailable = withContext(Dispatchers.IO) { Updates.check() } }
        if (Config.bool("resumeLast", false)) {
            scope.launch {
                kotlinx.coroutines.delay(4_000)
                channels.firstOrNull { it.id == Config.lastChannel }?.let { playChannel(it, channels.filter { c -> c.categoryId == it.categoryId }) }
            }
        }
    }

    /** La versión nueva: se instala sola si se puede; si no, se baja en el navegador. */
    fun actualizar(r: Updates.Release) {
        if (Updates.falla == null && Updates.puedeSola(r)) scope.launch { Updates.instalar(r) } else Updates.openInBrowser(r.url)
    }

    fun touchSettings() { settingsVersion++ }

    // ---------------- Proveedores ----------------

    fun addSource(src: SourceConfig) {
        if (sources.any { it.enabled && it.id != src.id } && !Licencia.permite("Varias listas")) return
        sources = sources.filter { it.id != src.id } + src
        Config.sources = sources
        tab = Tab.HOME
        refreshAll()
    }

    fun updateSource(src: SourceConfig) {
        sources = sources.map { if (it.id == src.id) src else it }
        Config.sources = sources
        refreshAll()
    }

    /** Enciende o apaga un proveedor. La versión gratis usa una lista a la vez. */
    fun setSourceEnabled(src: SourceConfig, enabled: Boolean) {
        if (enabled && sources.any { it.enabled && it.id != src.id } && !Licencia.permite("Varias listas")) return
        updateSource(src.copy(enabled = enabled))
    }

    fun removeSource(id: String) {
        sources = sources.filter { it.id != id }
        Config.sources = sources
        scope.launch(Dispatchers.IO) { ListCache.conservar(sources.map { it.id }) }
        if (sources.isEmpty()) { vueltaVivo++; vueltaVod++; loadingLive = false; loadingVod = false; status = null; playing = null; rawChannels = emptyList(); rawCategories = emptyList(); movies = emptyList(); series = emptyList() }
        else refreshAll()
    }

    // ---------------- Carga ----------------

    private class EnVivo(val cuenta: AccountInfo?, val categorias: List<Category>, val canales: List<Channel>)
    private class Vod(val catPeliculas: List<Category>, val peliculas: List<Movie>, val catSeries: List<Category>, val series: List<Series>) {
        val vacio get() = peliculas.isEmpty() && series.isEmpty()
    }

    private fun enVivo(src: SourceConfig, guardado: Boolean): EnVivo {
        val c = Catalog(src, guardado)
        return EnVivo(
            if (guardado) null else runCatching { c.account() }.getOrNull(),
            runCatching { c.liveCategories() }.getOrDefault(emptyList()),
            runCatching { c.liveChannels() }.getOrDefault(emptyList()),
        )
    }

    private fun vod(src: SourceConfig, guardado: Boolean): Vod {
        val c = Catalog(src, guardado)
        return Vod(c.movieCategories(), c.movies(), c.seriesCategories(), c.series())
    }

    private suspend fun <T> porProveedor(list: List<SourceConfig>, leer: (SourceConfig) -> T): List<T> =
        withContext(Dispatchers.IO) { list.map { async { leer(it) } }.awaitAll() }

    // Si se pide cargar de nuevo antes de terminar, vale solo la última vez
    private var vueltaVivo = 0
    private var vueltaVod = 0
    private var fallasVivo = 0

    /** Primero lo guardado en el PC, al instante; después lo del proveedor. Si no responde, queda lo guardado. */
    fun refreshLive() {
        val list = enabledSources
        val yo = ++vueltaVivo
        if (list.isEmpty()) { rawChannels = emptyList(); rawCategories = emptyList(); loadingLive = false; status = null; return }
        loadingLive = true
        status = null
        scope.launch {
            try {
                if (rawChannels.isEmpty()) {
                    val antes = porProveedor(list) { enVivo(it, guardado = true) }
                    if (yo != vueltaVivo) return@launch
                    rawCategories = antes.flatMap { it.categorias }
                    rawChannels = antes.flatMap { it.canales }
                }
                val caidos = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
                val ahora = porProveedor(list) { src ->
                    val r = enVivo(src, guardado = false)
                    if (r.canales.isNotEmpty() && r.categorias.isNotEmpty()) return@porProveedor r
                    val g = enVivo(src, guardado = true)
                    if (r.canales.isEmpty()) caidos += src.label
                    EnVivo(r.cuenta, r.categorias.ifEmpty { g.categorias }, r.canales.ifEmpty { g.canales })
                }
                if (yo != vueltaVivo) return@launch
                accounts = list.zip(ahora).associate { (s, r) -> s.id to r.cuenta }
                // Sin cambios no se toca nada: la pantalla no salta mientras se está mirando
                val canales = ahora.flatMap { it.canales }; val categorias = ahora.flatMap { it.categorias }
                val (igualC, igualG) = withContext(Dispatchers.Default) { (canales == rawChannels) to (categorias == rawCategories) }
                if (!igualG) rawCategories = categorias
                if (!igualC) rawChannels = canales
                status = when {
                    canales.isEmpty() -> "Tus listas no trajeron canales. Revisa Ajustes → Proveedores."
                    caidos.isNotEmpty() -> "${caidos.joinToString(" y ")} no responde. Se muestran los canales guardados."
                    else -> null
                }
                fallasVivo = if (caidos.isEmpty()) 0 else fallasVivo + 1
                if (caidos.isNotEmpty()) reintentarLista(yo)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "No se pudo cargar la lista: ${e.message}"
            } finally {
                if (yo == vueltaVivo) loadingLive = false
            }
        }
    }

    /** El proveedor no respondió: se vuelve a probar solo, cada vez más espaciado. */
    private fun reintentarLista(yo: Int) {
        scope.launch {
            kotlinx.coroutines.delay(listOf(60_000L, 180_000L, 600_000L).getOrElse(fallasVivo - 1) { 1_800_000L })
            if (yo != vueltaVivo) return@launch
            refreshLive()
            if (movies.isEmpty() && series.isEmpty()) ensureVod()
        }
    }

    fun ensureVod() {
        if (movies.isNotEmpty() || series.isNotEmpty() || loadingVod) return
        refreshVod()
    }

    fun refreshVod() {
        val list = enabledSources.filter { it.type == SourceType.XTREAM }
        val yo = ++vueltaVod
        if (list.isEmpty()) { loadingVod = false; return }
        loadingVod = true
        scope.launch {
            try {
                if (movies.isEmpty() && series.isEmpty()) {
                    val antes = porProveedor(list) { vod(it, guardado = true) }
                    if (yo != vueltaVod) return@launch
                    mostrarVod(antes)
                }
                val ahora = porProveedor(list) { src -> vod(src, guardado = false).let { if (it.vacio) vod(src, guardado = true) else it } }
                if (yo == vueltaVod) mostrarVod(ahora)
            } finally {
                if (yo == vueltaVod) loadingVod = false
            }
        }
    }

    private suspend fun mostrarVod(res: List<Vod>) {
        val p = res.flatMap { it.peliculas }; val s = res.flatMap { it.series }
        val (igualP, igualS) = withContext(Dispatchers.Default) { (p == movies) to (s == series) }
        movieCategoriesRaw = res.flatMap { it.catPeliculas }
        seriesCategoriesRaw = res.flatMap { it.catSeries }
        if (!igualP) movies = p
        if (!igualS) series = s
    }

    /** Recarga todo: canales, películas, series y la guía. */
    fun refreshAll() {
        shortEpg.clear(); epgRequested.clear()
        refreshLive()
        if (movies.isNotEmpty() || series.isNotEmpty()) { movies = emptyList(); series = emptyList(); refreshVod() }
        loadEpg(true)
    }

    fun loadEpg(force: Boolean) {
        val feeds = Config.epgFeeds
        if (feeds.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) { Epg.load(feeds, force) }
            epgVersion++
        }
    }

    // ---------------- Guía ----------------

    /** Programas de un canal: guía gratuita si calza; si no, la guía corta del proveedor. */
    fun programsFor(ch: Channel): List<Program> {
        epgVersion
        Epg.programsFor(ch.name)?.let { return it }
        shortEpg[ch.id]?.let { return it }
        if (Config.bool("providerEpg", true)) requestShortEpg(ch)
        return emptyList()
    }

    private fun requestShortEpg(ch: Channel) {
        val src = sources.firstOrNull { it.id == ch.sourceId } ?: return
        if (src.type != SourceType.XTREAM || !epgRequested.add(ch.id)) return
        scope.launch {
            val list = withContext(Dispatchers.IO) { epgGate.withPermit { Catalog(src).shortEpg(ch.streamId) } }
            shortEpg[ch.id] = list
        }
    }

    // ---------------- Perfiles ----------------

    fun switchProfile(id: String) {
        // Al primer perfil siempre se puede volver
        if (id != Config.profiles.firstOrNull()?.id && id != profileId && !Licencia.permite("Perfiles")) return
        Config.currentProfile = id
        profileId = id
        favorites = Config.favorites
        favoriteMovies = Config.favoriteMovies
        favoriteSeries = Config.favoriteSeries
        history = Config.history()
        unlocked = emptySet()
        showProfilePicker = false
    }

    // ---------------- Favoritos e historial ----------------

    // Quitar un favorito siempre se puede
    fun toggleFavorite(id: String) { if (id !in favorites && !Licencia.permite("Favoritos")) return; favorites = if (id in favorites) favorites - id else favorites + id; Config.favorites = favorites }
    fun toggleFavoriteMovie(id: String) { if (id !in favoriteMovies && !Licencia.permite("Favoritos")) return; favoriteMovies = if (id in favoriteMovies) favoriteMovies - id else favoriteMovies + id; Config.favoriteMovies = favoriteMovies }
    fun toggleFavoriteSeries(id: String) { if (id !in favoriteSeries && !Licencia.permite("Favoritos")) return; favoriteSeries = if (id in favoriteSeries) favoriteSeries - id else favoriteSeries + id; Config.favoriteSeries = favoriteSeries }

    fun play(req: PlayRequest, historyEntry: JSONObject? = null) {
        req.channelId?.let { Config.lastChannel = it }
        historyEntry?.let { Config.addHistory(it); history = Config.history() }
        playing = req
    }

    fun playChannel(ch: Channel, queue: List<Channel>) {
        play(
            PlayRequest(ch.display, ch.url, isLive = true, queue = queue, channelId = ch.id, logo = ch.logo),
            JSONObject().put("key", "ch:" + ch.id).put("type", "channel").put("id", ch.id).put("title", ch.display).put("logo", ch.logo ?: ""),
        )
    }

    fun playMovie(m: Movie) = play(
        PlayRequest(m.name, m.url, isLive = false, resumeId = "mv:${m.id}", logo = m.poster),
        JSONObject().put("key", "mv:" + m.id).put("type", "movie").put("id", m.id).put("title", m.name).put("logo", m.poster ?: ""),
    )

    fun playEpisode(s: Series, e: Episode) = play(
        PlayRequest("${s.name} · T${e.season} E${e.number}", e.url, isLive = false, resumeId = "ep:${e.id}", logo = s.cover),
        JSONObject().put("key", "se:" + s.id).put("type", "series").put("id", s.id).put("title", "${s.name} · T${e.season} E${e.number}").put("logo", s.cover ?: ""),
    )

    /** Cambio de canal dentro del reproductor: guarda último canal e historial sin reabrir el reproductor. */
    fun recordChannel(ch: Channel) {
        Config.lastChannel = ch.id
        Config.addHistory(JSONObject().put("key", "ch:" + ch.id).put("type", "channel").put("id", ch.id).put("title", ch.display).put("logo", ch.logo ?: ""))
        history = Config.history()
    }

    fun clearHistory() { Config.clearHistory(); history = emptyList() }
}
