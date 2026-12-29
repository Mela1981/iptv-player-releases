/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 * Ficha de una película o serie: imagen ancha, sinopsis, reparto y episodios.
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun JSONObject?.dato(vararg k: String): String =
    this?.let { o -> k.firstNotNullOfOrNull { o.optString(it).trim().takeIf { v -> v.isNotEmpty() && v != "null" } } }.orEmpty()

@Composable
fun FichaScreen(state: AppState, ficha: Ficha, onBack: () -> Unit) {
    val base = remember(ficha) { when (ficha) { is Ficha.Pelicula -> ficha.movie.destacado(); is Ficha.Serie -> ficha.series.destacado() } }
    LaunchedEffect(base.key) { completar(state, base) }
    val d = completadas[base.key] ?: base
    // Reparto, dirección y duración vienen solo en la ficha completa
    val info by produceState<JSONObject?>(null, base.key) {
        value = withContext(Dispatchers.IO) {
            when (ficha) {
                is Ficha.Pelicula -> state.catalogFor(ficha.movie.id.substringBefore(':'))?.movieInfo(ficha.movie.rawId)
                is Ficha.Serie -> state.catalogFor(ficha.series.id.substringBefore(':'))?.seriesInfo(ficha.series.rawId)
            } ?: JSONObject()
        }
    }
    val episodios by produceState<List<Episode>?>(null, base.key) {
        if (ficha is Ficha.Serie) value = withContext(Dispatchers.IO) {
            runCatching { state.catalogFor(ficha.series.id.substringBefore(':'))?.episodes(ficha.series.rawId).orEmpty() }.getOrDefault(emptyList())
        }
    }
    var temporada by remember(base.key) { mutableStateOf(-1) }
    val temporadas = episodios.orEmpty().map { it.season }.distinct().sorted()
    val actual = if (temporada in temporadas) temporada else temporadas.firstOrNull() ?: 1

    // Tapa por completo la sección de abajo, que sigue donde estaba
    Box(Modifier.fillMaxSize().background(Brand.Black).clickable(null, null) {}) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                Box(Modifier.fillMaxWidth().heightIn(min = 500.dp)) {
                    Box(Modifier.matchParentSize()) { FondoAncho(d)
                        // La ficha lleva más texto que la portada: se oscurece también el centro
                        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0.3f to Color(0xD90A0B0E), 0.62f to Color(0x990A0B0E), 0.95f to Color.Transparent))) }
                    Row(Modifier.padding(start = Margen + 28.dp, end = Margen, top = 92.dp, bottom = 20.dp).align(Alignment.BottomStart)) {
                        if (d.backdrop != null) RemoteImage(d.poster, d.title, Modifier.width(220.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)), ContentScale.Crop, max = 600)
                        Column(Modifier.padding(start = if (d.backdrop != null) 32.dp else 0.dp).widthIn(max = 640.dp)) {
                            Text(d.title, color = Color.White, fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            val extra = when (ficha) { is Ficha.Pelicula -> info.dato("duration"); is Ficha.Serie -> if (temporadas.isEmpty()) "" else if (temporadas.size == 1) "1 temporada" else "${temporadas.size} temporadas" }
                            Datos(d.year, d.genre, d.rating, Modifier.padding(top = 10.dp), extra)
                            Text(d.plot.ifBlank { if (info == null) "Cargando la ficha…" else "Tu proveedor no incluye una descripción." }, color = Color(0xFFD5D7DD), fontSize = 15.sp, lineHeight = 23.sp, maxLines = 7, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp))
                            listOf("Reparto" to info.dato("cast", "actors"), "Dirección" to info.dato("director")).filter { it.second.isNotBlank() }.forEach { (k, v) ->
                                Row(Modifier.padding(top = 8.dp)) {
                                    Text(k, color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.width(76.dp))
                                    Text(v, color = Color(0xFFD5D7DD), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                when (ficha) {
                                    is Ficha.Pelicula -> Boton(if (Config.resumePosition("mv:${ficha.movie.id}") > 5_000) "Continuar" else "Reproducir", Icons.Filled.PlayArrow) { state.playMovie(ficha.movie) }
                                    is Ficha.Serie -> siguienteEpisodio(episodios.orEmpty())?.let { e ->
                                        Boton("Ver T${e.season} E${e.number}", Icons.Filled.PlayArrow) { state.playEpisode(ficha.series, e) }
                                    }
                                }
                                val fav = when (ficha) { is Ficha.Pelicula -> ficha.movie.id in state.favoriteMovies; is Ficha.Serie -> ficha.series.id in state.favoriteSeries }
                                Boton(if (fav) "En tu Biblioteca" else "Guardar", if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, principal = false) {
                                    when (ficha) { is Ficha.Pelicula -> state.toggleFavoriteMovie(ficha.movie.id); is Ficha.Serie -> state.toggleFavoriteSeries(ficha.series.id) }
                                }
                            }
                        }
                    }
                }
            }
            if (ficha is Ficha.Serie) {
                val eps = episodios
                when {
                    eps == null -> item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Red) } }
                    eps.isEmpty() -> item { Text("Esta serie no tiene episodios disponibles.", color = Brand.Muted, modifier = Modifier.padding(horizontal = Margen + 28.dp, vertical = 20.dp)) }
                    else -> {
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = Margen + 28.dp, vertical = 12.dp)) {
                                item { Pestanas(temporadas.map { it to "Temporada $it" }, actual) { temporada = it } }
                            }
                        }
                        items(eps.filter { it.season == actual }, key = { it.id }) { e -> Episodio(state, ficha.series, e) }
                    }
                }
            }
        }
        Box(Modifier.padding(start = 24.dp, top = 20.dp)) { BotonRedondo(Icons.AutoMirrored.Filled.ArrowBack, "Volver", fondo = Color(0x99000000), onClick = onBack) }
    }
}

/** El que se dejó a medias, o el primero. */
private fun siguienteEpisodio(eps: List<Episode>): Episode? =
    eps.lastOrNull { Config.resumePosition("ep:${it.id}") > 5_000 } ?: eps.firstOrNull()

@Composable
private fun Episodio(state: AppState, s: Series, e: Episode) {
    val visto = Config.resumePosition("ep:${e.id}")
    Row(
        Modifier.padding(horizontal = Margen + 28.dp, vertical = 5.dp).fillMaxWidth().height(104.dp).tocable(fondo = Brand.Card) { state.playEpisode(s, e) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
            RemoteImage(e.image ?: s.backdrop ?: s.cover, e.title, Modifier.fillMaxSize(), ContentScale.Crop)
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            Text("${e.number}. ${e.title}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.plot.isNotBlank()) Text(e.plot, color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            if (visto > 5_000) Text("Continuar viendo", color = Color(0xFFFF5A52), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
        }
    }
}
