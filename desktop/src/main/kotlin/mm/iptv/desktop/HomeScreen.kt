/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 * Inicio: portada con destacados, lo que dan ahora y filas de pósters, igual que en Android.
 */
package mm.iptv.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Una película o serie tal como la muestra la portada. */
data class Destacado(
    val key: String, val title: String, val poster: String?, val backdrop: String?, val plot: String,
    val year: String, val genre: String, val rating: String, val ficha: Ficha,
)

/** Datos de la ficha que faltaban en la lista; se piden una vez por sesión. */
val completadas = mutableStateMapOf<String, Destacado>()

fun Movie.destacado() = Destacado("m$id", name, poster, null, "", "", "", rating, Ficha.Pelicula(this))
fun Series.destacado() = Destacado("s$id", name, cover, backdrop, plot, year, genre, rating, Ficha.Serie(this))

private fun JSONObject.texto(vararg claves: String): String =
    claves.firstNotNullOfOrNull { k -> optString(k).trim().takeIf { it.isNotEmpty() && it != "null" } }.orEmpty()

/** Completa con la ficha del proveedor. Sin red o sin datos, queda igual. */
suspend fun completar(state: AppState, d: Destacado): Destacado {
    completadas[d.key]?.let { return it }
    val info = withContext(Dispatchers.IO) {
        when (val f = d.ficha) {
            is Ficha.Pelicula -> state.catalogFor(f.movie.id.substringBefore(':'))?.movieInfo(f.movie.rawId)
            is Ficha.Serie -> if (d.backdrop != null && d.plot.isNotBlank()) null else state.catalogFor(f.series.id.substringBefore(':'))?.seriesInfo(f.series.rawId)
        }
    }
    val out = if (info == null) d else d.copy(
        backdrop = d.backdrop ?: state.sources.firstOrNull()?.let { Catalog(it).primeraImagen(info.opt("backdrop_path")) },
        poster = d.poster ?: info.texto("cover_big", "movie_image", "cover").takeIf { it.startsWith("http") },
        plot = d.plot.ifBlank { info.texto("plot", "description") },
        year = d.year.ifBlank { info.texto("releasedate", "releaseDate", "release_date").take(4).filter(Char::isDigit) },
        genre = d.genre.ifBlank { info.texto("genre") },
        rating = d.rating.ifBlank { info.texto("rating") },
    )
    completadas[d.key] = out
    return out
}

private enum class Seccion(val label: String) { TODO("Recomendados"), PELIS("Películas"), SERIES("Series"), NINOS("Niños") }

private val INFANTIL = Regex("""\bkids?\b|infantil|niñ[oa]s|\bninos\b|dibujos animados""", RegexOption.IGNORE_CASE)

@Composable
fun HomeScreen(state: AppState) {
    val xtream = state.anyXtream
    LaunchedEffect(xtream) { if (xtream) state.ensureVod() }
    var elegida by remember { mutableStateOf(Seccion.TODO) }
    val pelis = remember(state.movies, state.settingsVersion, state.unlocked) { state.homeMovies.map { it.destacado() } }
    val series = remember(state.series, state.settingsVersion, state.unlocked) { state.homeSeries.map { it.destacado() } }
    val catPelis = state.movieCategories()
    val catSeries = state.seriesCategories()
    val ninosPelis = remember(pelis) { val c = catPelis.filter { INFANTIL.containsMatchIn(it.name) }.map { it.id }.toSet(); pelis.filter { (it.ficha as Ficha.Pelicula).movie.categoryId in c } }
    val ninosSeries = remember(series) { val c = catSeries.filter { INFANTIL.containsMatchIn(it.name) }.map { it.id }.toSet(); series.filter { (it.ficha as Ficha.Serie).series.categoryId in c } }
    val secciones = buildList {
        add(Seccion.TODO)
        if (pelis.isNotEmpty()) add(Seccion.PELIS)
        if (series.isNotEmpty()) add(Seccion.SERIES)
        if (ninosPelis.isNotEmpty() || ninosSeries.isNotEmpty()) add(Seccion.NINOS)
    }
    val sec = if (elegida in secciones) elegida else Seccion.TODO
    val filaPelis = when (sec) { Seccion.TODO, Seccion.PELIS -> pelis; Seccion.NINOS -> ninosPelis; Seccion.SERIES -> emptyList() }
    val filaSeries = when (sec) { Seccion.TODO, Seccion.SERIES -> series; Seccion.NINOS -> ninosSeries; Seccion.PELIS -> emptyList() }
    val portada = remember(sec, filaPelis, filaSeries) {
        buildList { for (i in 0 until 8) { filaPelis.getOrNull(i)?.let(::add); filaSeries.getOrNull(i)?.let(::add) } }.take(8)
    }
    LaunchedEffect(portada) { portada.forEach { completar(state, it) } }
    val now = ahora()
    val chile = remember(state.channels, state.settingsVersion) { state.chileanChannels.take(16) }
    val favoritos = state.channels.filter { it.id in state.favorites }

    Box(Modifier.fillMaxSize()) {
        key(sec) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
                item(key = "portada") {
                    when {
                        portada.isNotEmpty() -> Portada(state, portada)
                        xtream && state.loadingVod -> PortadaVacia(true)
                        else -> PortadaVacia(false)
                    }
                }
                if (sec == Seccion.TODO) {
                    if (state.history.isNotEmpty()) item(key = "seguir") {
                        Fila("Seguir viendo", { state.tab = Tab.MY_VIEW }) {
                            items(state.history.take(15), key = { it.optString("key") }) { h -> HistoryCard(state, h, Modifier.width(250.dp)) }
                        }
                    }
                    if (chile.isNotEmpty()) item(key = "chile") { FilaCanales(state, "Ahora en Chile", chile, now) }
                    if (favoritos.isNotEmpty()) item(key = "favoritos") { FilaCanales(state, "Tus canales favoritos", favoritos, now) }
                }
                filaPosters("pelis", if (sec == Seccion.PELIS) "Lo más nuevo" else "Películas", filaPelis.take(24), state, if (sec == Seccion.NINOS) null else ({ state.tab = Tab.MOVIES }))
                filaPosters("series", if (sec == Seccion.SERIES) "Lo más nuevo" else "Series", filaSeries.take(24), state, if (sec == Seccion.NINOS) null else ({ state.tab = Tab.SERIES }))
                // En cada sección, una fila por categoría del proveedor
                if (sec == Seccion.PELIS) catPelis.mapNotNull { c -> filaPelis.filter { (it.ficha as Ficha.Pelicula).movie.categoryId == c.id }.take(20).takeIf { it.size > 3 }?.let { c to it } }.take(8)
                    .forEach { (c, l) -> filaPosters("p" + c.id, c.name, l, state, null) }
                if (sec == Seccion.SERIES) catSeries.mapNotNull { c -> filaSeries.filter { (it.ficha as Ficha.Serie).series.categoryId == c.id }.take(20).takeIf { it.size > 3 }?.let { c to it } }.take(8)
                    .forEach { (c, l) -> filaPosters("s" + c.id, c.name, l, state, null) }
            }
        }
        // Encima de la portada: secciones y hora
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC0A0B0E), Color.Transparent))).padding(horizontal = Margen, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (secciones.size > 1) Pestanas(secciones.map { it to it.label }, sec) { elegida = it }
            Spacer(Modifier.weight(1f))
            Reloj()
        }
    }
}

private fun LazyListScope.filaPosters(id: String, titulo: String, lista: List<Destacado>, state: AppState, onMore: (() -> Unit)?) {
    if (lista.isEmpty()) return
    item(key = id) {
        Fila(titulo, onMore) {
            items(lista, key = { it.key }) { d ->
                val fav = when (val f = d.ficha) { is Ficha.Pelicula -> f.movie.id in state.favoriteMovies; is Ficha.Serie -> f.series.id in state.favoriteSeries }
                Poster((completadas[d.key] ?: d).poster, d.title, d.rating, fav, Modifier.width(152.dp), conNombre = false) { state.ficha = d.ficha }
            }
        }
    }
}

@Composable
private fun Portada(state: AppState, lista: List<Destacado>) {
    var i by remember(lista) { mutableIntStateOf(0) }
    val src = remember { MutableInteractionSource() }
    val hover by src.collectIsHoveredAsState()
    val base = lista[i.coerceIn(lista.indices)]
    Box(Modifier.fillMaxWidth().height(470.dp).hoverable(src)) {
        Crossfade(base, animationSpec = tween(450)) { b ->
            val d = completadas[b.key] ?: b
            Box(Modifier.fillMaxSize()) { FondoAncho(d) }
        }
        val d = completadas[base.key] ?: base
        Column(Modifier.align(Alignment.BottomStart).padding(start = Margen + 28.dp, bottom = 46.dp).widthIn(max = 600.dp)) {
            Text(if (d.ficha is Ficha.Serie) "SERIE" else "PELÍCULA", color = Color(0xFFFF5A52), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text(d.title, color = Color.White, fontSize = 42.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Datos(d.year, d.genre, d.rating, Modifier.padding(top = 8.dp))
            if (d.plot.isNotBlank()) Text(d.plot, color = Color(0xFFD5D7DD), fontSize = 15.sp, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val f = d.ficha) {
                    is Ficha.Pelicula -> {
                        Boton(if (Config.resumePosition("mv:${f.movie.id}") > 5_000) "Continuar" else "Reproducir", Icons.Filled.PlayArrow) { state.playMovie(f.movie) }
                        Boton("Más información", Icons.Filled.Info, principal = false) { state.ficha = f }
                    }
                    is Ficha.Serie -> Boton("Ver episodios", Icons.Filled.PlayArrow) { state.ficha = f }
                }
            }
        }
        Flecha(hover && i > 0, true, Modifier.align(Alignment.CenterStart)) { i-- }
        Flecha(hover && i < lista.lastIndex, false, Modifier.align(Alignment.CenterEnd)) { i++ }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = Margen, bottom = 50.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lista.indices.forEach { n ->
                val on = n == i
                Box(Modifier.width(if (on) 24.dp else 8.dp).height(8.dp).clip(CircleShape).background(if (on) Brand.Red else Color(0x80FFFFFF)).pointerHoverIcon(PointerIcon.Hand).clickable { i = n })
            }
        }
    }
}

/** Imagen ancha a la derecha que se funde con el fondo. Si solo hay póster, va entero sobre su versión borrosa. */
@Composable
fun BoxScope.FondoAncho(d: Destacado) {
    if (d.backdrop != null) {
        RemoteImage(d.backdrop, d.title, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.82f), ContentScale.Crop, max = 1600, alignment = Alignment.TopCenter) {}
    } else if (d.poster != null) {
        RemoteImage(d.poster, d.title, Modifier.fillMaxSize().blur(48.dp), ContentScale.Crop, max = 200) {}
        Box(Modifier.fillMaxSize().background(Color(0x99000000)))
        RemoteImage(d.poster, d.title, Modifier.align(Alignment.CenterEnd).padding(end = 110.dp, top = 76.dp, bottom = 40.dp).fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)), ContentScale.Crop, max = 600) {}
    }
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.16f to Brand.Black, 0.45f to Color(0xB30A0B0E), 0.8f to Color.Transparent)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Brand.Black)))
}

@Composable
fun Datos(year: String, genre: String, rating: String, modifier: Modifier = Modifier, extra: String = "") {
    val partes = listOf(year, genre, extra).filter { it.isNotBlank() }
    val conPuntaje = (rating.toDoubleOrNull() ?: 0.0) in 0.1..10.0
    if (partes.isEmpty() && !conPuntaje) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Puntaje(rating)
        partes.forEach { Text(it, color = Color(0xFFD5D7DD), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun PortadaVacia(cargando: Boolean) {
    Column(
        Modifier.fillMaxWidth().height(if (cargando) 420.dp else 230.dp).background(Brush.verticalGradient(listOf(Color(0xFF2A0B0A), Brand.Black))).padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (cargando) { CircularProgressIndicator(color = Brand.Red); Spacer(Modifier.height(16.dp)); Text("Preparando tus películas y series…", color = Brand.Muted) }
        else { MmLogo(76.dp, fondo = false); Text("Tu lista, en grande", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
    }
}

// ---------------- Canales ----------------

@Composable
private fun FilaCanales(state: AppState, titulo: String, lista: List<Channel>, now: Long) {
    Fila(titulo, { state.tab = Tab.LIVE }) {
        items(lista, key = { it.id }) { ch ->
            val p = state.programsFor(ch).firstOrNull { it.start <= now && it.end > now }
            Column(Modifier.width(262.dp).height(122.dp).tocable(fondo = Brand.Card) { state.playChannel(ch, lista) }) {
                Row(Modifier.weight(1f).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(ch, Modifier.size(58.dp), 18.sp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(p?.title ?: ch.display, color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (p != null) Text(ch.display, color = Brand.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(Modifier.padding(start = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Brand.Red))
                    Spacer(Modifier.width(7.dp))
                    Text(if (p != null) "Quedan ${(p.end - now + 59_999) / 60_000} min" else "En vivo", color = Color(0xFFD0D3DA), fontSize = 12.sp)
                }
                Avance(p?.avance(now) ?: 0f, Modifier.fillMaxWidth(), 4.dp)
            }
        }
    }
}

/** Tarjeta de lo último que se vio: canal, película o serie. */
@Composable
fun HistoryCard(state: AppState, h: JSONObject, modifier: Modifier = Modifier) {
    val type = h.optString("type")
    val id = h.optString("id")
    val titulo = h.optString("title")
    val logo = h.optString("logo").ifBlank { null }
    Row(
        modifier.height(96.dp).tocable(fondo = Brand.Card) {
            when (type) {
                "channel" -> state.channels.firstOrNull { it.id == id }?.let { ch -> state.playChannel(ch, state.channels.filter { it.categoryId == ch.categoryId }) }
                "movie" -> state.movies.firstOrNull { it.id == id }?.let(state::playMovie)
                "series" -> state.series.firstOrNull { it.id == id }?.let { state.ficha = Ficha.Serie(it) } ?: run { state.tab = Tab.SERIES }
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (type == "channel") Box(Modifier.padding(start = 12.dp).size(64.dp).clip(Brand.Small).background(if (logo == null) colorDe(titulo) else Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
            RemoteImage(logo, titulo, Modifier.fillMaxSize().padding(5.dp), max = 260) { Text(iniciales(titulo), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        } else RemoteImage(logo, titulo, Modifier.fillMaxHeight().aspectRatio(2f / 3f), ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(titulo, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (type == "channel") Icons.Filled.LiveTv else Icons.Filled.Movie, null, tint = Brand.Red, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(when (type) { "channel" -> "En vivo"; "movie" -> "Película"; else -> "Serie" }, color = Brand.Muted, fontSize = 12.sp)
            }
        }
    }
}
