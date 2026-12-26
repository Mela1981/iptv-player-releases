/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

private const val FAV = "__fav"
private const val ALL = "__all"

// ---------------- Piezas comunes ----------------

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, cursorColor = Brand.Red),
        modifier = modifier,
    )
}

@Composable
private fun CategoryColumn(items: List<Triple<String, String, Boolean>>, selected: String, onSelect: (String) -> Unit) {
    var filter by remember { mutableStateOf("") }
    Column(Modifier.width(270.dp).fillMaxHeight().background(Brand.Surface)) {
        SearchBox(filter, { filter = it }, "Buscar grupo", Modifier.fillMaxWidth().padding(10.dp))
        LazyColumn {
            items(items.filter { filter.isBlank() || it.second.contains(filter, ignoreCase = true) }, key = { it.first }) { (id, name, locked) ->
                val on = id == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                        .background(if (on) Brand.Red else Color.Transparent, Brand.Small)
                        .clickable { onSelect(id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        name,
                        color = if (on) Color.White else Brand.Text,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (locked) Icon(Icons.Filled.Lock, "Bloqueada", tint = Brand.Muted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun Loading(text: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Brand.Red)
        Spacer(Modifier.height(12.dp))
        Text(text, color = Brand.Muted)
    }
}

@Composable
fun Empty(title: String, body: String) {
    Column(Modifier.fillMaxSize().padding(40.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Brand.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Brand.Muted)
    }
}

private fun hhmm(ms: Long) = SimpleDateFormat("HH:mm").format(Date(ms))

/** Pide el PIN del control parental. */
@Composable
fun PinDialog(title: String, onOk: () -> Unit, onDismiss: () -> Unit, expected: String = Config.parentalPin) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Brand.Card,
        title = { Text(title, color = Brand.Text) },
        text = {
            Column {
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8); wrong = false },
                    label = { Text("PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, cursorColor = Brand.Red),
                )
                if (wrong) Text("PIN incorrecto", color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            Button(onClick = { if (pin == expected) onOk() else wrong = true }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = Brand.Muted) } },
    )
}

@Composable
fun ChannelRow(state: AppState, ch: Channel, queue: List<Channel>) {
    val programs = state.programsFor(ch)
    val now = System.currentTimeMillis()
    val cur = programs.firstOrNull { it.start <= now && it.end > now }
    val next = programs.firstOrNull { it.start > now }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .background(Brand.Card, Brand.Small)
            .clickable { state.playChannel(ch, queue) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(ch.number.toString(), color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.width(56.dp))
        RemoteImage(ch.logo, ch.display, Modifier.size(width = 72.dp, height = 46.dp).clip(Brand.Small))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ch.display, color = Brand.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (ch.variants.size > 1) Text("  ${ch.variants.size} calidades", color = Brand.Red, fontSize = 13.sp)
            }
            if (cur != null) {
                Text("${hhmm(cur.start)}  ${cur.title}", color = Brand.Text.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val p = ((now - cur.start).toFloat() / (cur.end - cur.start).coerceAtLeast(1L)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { p }, color = Brand.Red, trackColor = Brand.Line, modifier = Modifier.fillMaxWidth(0.6f).padding(vertical = 4.dp).height(3.dp))
                if (next != null) Text("Siguiente ${hhmm(next.start)} ${next.title}", color = Brand.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text("No hay información de la guía", color = Brand.Muted, fontSize = 13.sp)
            }
        }
        val fav = ch.id in state.favorites
        IconButton(onClick = { state.toggleFavorite(ch.id) }) {
            Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorito", tint = if (fav) Brand.Red else Brand.Muted)
        }
    }
}

// ---------------- TV en vivo ----------------

@Composable
fun LiveScreen(state: AppState) {
    var selected by remember { mutableStateOf(Config.str("lastLiveCategory", ALL)) }
    var query by remember { mutableStateOf("") }
    var askPin by remember { mutableStateOf<String?>(null) }
    val all = state.channels
    if (state.loadingLive && all.isEmpty()) { Loading("Cargando canales…"); return }
    if (all.isEmpty()) { Empty("No hay canales", "Toca Actualizar (arriba) o revisa Ajustes → Proveedores."); return }
    val locked = Config.lockedCategories
    val cats = listOf(Triple(FAV, "★ Favoritos", false), Triple(ALL, "Todos (${all.size})", false)) +
        state.liveCategories().map { Triple(it.id, it.name, Config.parentalPin.isNotBlank() && it.id in locked) }
    val effective = if (state.isLocked(selected)) ALL else selected
    val shown = remember(effective, query, all, state.favorites, state.unlocked) {
        val base = when (effective) {
            ALL -> all.filter { !state.isLocked(it.categoryId) }
            FAV -> all.filter { it.id in state.favorites }
            else -> all.filter { it.categoryId == effective }
        }
        if (query.isBlank()) base else base.filter { it.display.contains(query, ignoreCase = true) }
    }
    Row(Modifier.fillMaxSize()) {
        CategoryColumn(cats, effective) { id ->
            if (state.isLocked(id)) askPin = id else { selected = id; Config.setStr("lastLiveCategory", id) }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cats.firstOrNull { it.first == effective }?.second ?: "", color = Brand.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                SearchBox(query, { query = it }, "Buscar canal", Modifier.width(300.dp))
            }
            if (shown.isEmpty()) Empty("Sin canales aquí", if (effective == FAV) "Marca canales con la estrella para verlos aquí." else "Prueba con otro grupo.")
            else LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.id }) { ch -> ChannelRow(state, ch, shown) }
            }
        }
    }
    askPin?.let { id ->
        PinDialog("Categoría bloqueada", onOk = { state.unlocked = state.unlocked + id; selected = id; askPin = null }, onDismiss = { askPin = null })
    }
}

// ---------------- Mi vista ----------------

@Composable
fun MyViewScreen(state: AppState) {
    LaunchedEffect(Unit) { if (state.anyXtream) state.ensureVod() }
    if (state.history.isEmpty()) { Empty("Aún no hay nada en Mi vista", "Aquí aparece lo último que viste: canales, películas y series."); return }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Visto recientemente", color = Brand.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { state.clearHistory() }) { Text("Borrar historial", color = Brand.Red) }
        }
        LazyVerticalGrid(GridCells.Adaptive(300.dp), Modifier.fillMaxSize()) {
            items(state.history, key = { it.optString("key") }) { h -> HistoryCard(state, h, Modifier.padding(6.dp).fillMaxWidth()) }
        }
    }
}

// ---------------- Películas ----------------

enum class Sort(val label: String) { PROVIDER("Proveedor"), NEWEST("Más recientes"), OLDEST("Más antiguas"), TITLE("A-Z") }

@Composable
fun MoviesScreen(state: AppState) {
    LaunchedEffect(Unit) { state.ensureVod() }
    var selected by remember { mutableStateOf(ALL) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.PROVIDER) }
    var open by remember { mutableStateOf<Movie?>(null) }
    var askPin by remember { mutableStateOf<String?>(null) }
    val movies = state.visibleMovies
    if (state.loadingVod && movies.isEmpty()) { Loading("Cargando películas…"); return }
    if (movies.isEmpty()) { Empty("No hay películas", "Tu proveedor no devolvió películas."); return }
    val locked = Config.lockedCategories
    val cats = listOf(Triple(FAV, "★ Favoritas", false), Triple(ALL, "Todas (${movies.size})", false)) +
        state.movieCategories().map { Triple(it.id, it.name, Config.parentalPin.isNotBlank() && it.id in locked) }
    val shown = remember(selected, query, sort, movies, state.favoriteMovies, state.unlocked) {
        var l = when (selected) {
            ALL -> movies.filter { !state.isLocked(it.categoryId) }
            FAV -> movies.filter { it.id in state.favoriteMovies }
            else -> movies.filter { it.categoryId == selected }
        }
        if (query.isNotBlank()) l = l.filter { it.name.contains(query, ignoreCase = true) }
        when (sort) {
            Sort.PROVIDER -> l
            Sort.NEWEST -> l.sortedByDescending { it.added }
            Sort.OLDEST -> l.sortedBy { it.added }
            Sort.TITLE -> l.sortedBy { it.name.lowercase() }
        }
    }
    Row(Modifier.fillMaxSize()) {
        CategoryColumn(cats, selected) { id -> if (state.isLocked(id)) askPin = id else selected = id }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Toolbar(query, { query = it }, "Buscar película", sort) { sort = it }
            LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                items(shown, key = { it.id }) { m -> Poster(m.poster, m.name, m.rating, m.id in state.favoriteMovies) { open = m } }
            }
        }
    }
    open?.let { m -> MovieDialog(state, m) { open = null } }
    askPin?.let { id -> PinDialog("Categoría bloqueada", onOk = { state.unlocked = state.unlocked + id; selected = id; askPin = null }, onDismiss = { askPin = null }) }
}

@Composable
private fun Toolbar(query: String, onQuery: (String) -> Unit, hint: String, sort: Sort, onSort: (Sort) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchBox(query, onQuery, hint, Modifier.width(320.dp))
        Spacer(Modifier.weight(1f))
        Sort.entries.forEach { s ->
            Text(
                s.label, color = if (s == sort) Color.White else Brand.Muted,
                modifier = Modifier.background(if (s == sort) Brand.Red else Brand.Card, Brand.Small).clickable { onSort(s) }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Poster(url: String?, title: String, rating: String, favorite: Boolean, onClick: () -> Unit) {
    Column(Modifier.padding(6.dp).clickable(onClick = onClick)) {
        Box {
            RemoteImage(url, title, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(Brand.Small), contentScale = ContentScale.Crop)
            val r = rating.toDoubleOrNull()
            Row(Modifier.padding(6.dp)) {
                if (r != null && r > 0) {
                    Text("★ %.1f".format(r), color = Color.White, fontSize = 12.sp,
                        modifier = Modifier.background(Color(0xCC000000), Brand.Small).padding(horizontal = 6.dp, vertical = 2.dp))
                }
                if (favorite) Icon(Icons.Filled.Star, "Favorita", tint = Brand.Red, modifier = Modifier.padding(start = 4.dp).size(18.dp))
            }
        }
        Text(title, color = Brand.Text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun MovieDialog(state: AppState, m: Movie, onDismiss: () -> Unit) {
    val info by produceState<org.json.JSONObject?>(null, m.id) {
        value = withContext(Dispatchers.IO) { runCatching { state.catalogFor(m.id.substringBefore(':'))?.movieInfo(m.rawId) }.getOrNull() }
    }
    val resume = Config.resumePosition("mv:${m.id}")
    val fav = m.id in state.favoriteMovies
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Brand.Card,
        title = { Text(m.name, color = Brand.Text) },
        text = {
            Row {
                RemoteImage(m.poster, m.name, Modifier.width(180.dp).aspectRatio(2f / 3f).clip(Brand.Small), contentScale = ContentScale.Crop)
                Column(Modifier.padding(start = 18.dp).width(400.dp)) {
                    val i = info
                    val meta = listOfNotNull(
                        i?.optString("releasedate")?.take(4)?.takeIf { it.isNotBlank() },
                        i?.optString("genre")?.takeIf { it.isNotBlank() },
                        i?.optString("duration")?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, color = Brand.Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(i?.optString("plot")?.ifBlank { null } ?: if (i == null) "Cargando…" else "Sin descripción.", color = Brand.Text)
                    i?.optString("cast")?.takeIf { it.isNotBlank() }?.let { Text("Reparto: $it", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp), maxLines = 3, overflow = TextOverflow.Ellipsis) }
                    TextButton(onClick = { state.toggleFavoriteMovie(m.id) }) {
                        Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, null, tint = Brand.Red)
                        Spacer(Modifier.width(6.dp))
                        Text(if (fav) "Quitar de la Biblioteca" else "Agregar a la Biblioteca", color = Brand.Text)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); state.playMovie(m) }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) {
                Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp))
                Text(if (resume > 5_000) "Continuar" else "Reproducir")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar", color = Brand.Muted) } },
    )
}

// ---------------- Series ----------------

@Composable
fun SeriesScreen(state: AppState) {
    LaunchedEffect(Unit) { state.ensureVod() }
    var selected by remember { mutableStateOf(ALL) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.PROVIDER) }
    var open by remember { mutableStateOf<Series?>(null) }
    var askPin by remember { mutableStateOf<String?>(null) }
    val o = open
    if (o != null) { SeriesDetail(state, o) { open = null }; return }
    val list = state.visibleSeries
    if (state.loadingVod && list.isEmpty()) { Loading("Cargando series…"); return }
    if (list.isEmpty()) { Empty("No hay series", "Tu proveedor no devolvió series."); return }
    val locked = Config.lockedCategories
    val cats = listOf(Triple(FAV, "★ Favoritas", false), Triple(ALL, "Todas (${list.size})", false)) +
        state.seriesCategories().map { Triple(it.id, it.name, Config.parentalPin.isNotBlank() && it.id in locked) }
    val shown = remember(selected, query, sort, list, state.favoriteSeries, state.unlocked) {
        var l = when (selected) {
            ALL -> list.filter { !state.isLocked(it.categoryId) }
            FAV -> list.filter { it.id in state.favoriteSeries }
            else -> list.filter { it.categoryId == selected }
        }
        if (query.isNotBlank()) l = l.filter { it.name.contains(query, ignoreCase = true) }
        when (sort) {
            Sort.PROVIDER -> l
            Sort.NEWEST -> l.sortedByDescending { it.modified }
            Sort.OLDEST -> l.sortedBy { it.modified }
            Sort.TITLE -> l.sortedBy { it.name.lowercase() }
        }
    }
    Row(Modifier.fillMaxSize()) {
        CategoryColumn(cats, selected) { id -> if (state.isLocked(id)) askPin = id else selected = id }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Toolbar(query, { query = it }, "Buscar serie", sort) { sort = it }
            LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                items(shown, key = { it.id }) { s -> Poster(s.cover, s.name, s.rating, s.id in state.favoriteSeries) { open = s } }
            }
        }
    }
    askPin?.let { id -> PinDialog("Categoría bloqueada", onOk = { state.unlocked = state.unlocked + id; selected = id; askPin = null }, onDismiss = { askPin = null }) }
}

@Composable
fun SeriesDetail(state: AppState, s: Series, onBack: () -> Unit) {
    val episodes by produceState<List<Episode>?>(null, s.id) {
        value = withContext(Dispatchers.IO) { runCatching { state.catalogFor(s.id.substringBefore(':'))?.episodes(s.rawId).orEmpty() }.getOrDefault(emptyList()) }
    }
    var season by remember { mutableStateOf(-1) }
    val fav = s.id in state.favoriteSeries
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = Brand.Text) }
            RemoteImage(s.cover, s.name, Modifier.width(150.dp).aspectRatio(2f / 3f).clip(Brand.Small), contentScale = ContentScale.Crop)
            Column(Modifier.padding(start = 18.dp).weight(1f)) {
                Text(s.name, color = Brand.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(s.plot.ifBlank { "Sin descripción." }, color = Brand.Muted, maxLines = 6, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { state.toggleFavoriteSeries(s.id) }) {
                    Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, null, tint = Brand.Red)
                    Spacer(Modifier.width(6.dp))
                    Text(if (fav) "Quitar de la Biblioteca" else "Agregar a la Biblioteca", color = Brand.Text)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val eps = episodes
        when {
            eps == null -> Loading("Cargando episodios…")
            eps.isEmpty() -> Empty("Sin episodios", "Esta serie no tiene episodios disponibles.")
            else -> {
                val seasons = eps.map { it.season }.distinct().sorted()
                val cur = if (season in seasons) season else seasons.first()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons) { n ->
                        Text("Temporada $n", color = if (n == cur) Color.White else Brand.Muted,
                            modifier = Modifier.background(if (n == cur) Brand.Red else Brand.Card, Brand.Small).clickable { season = n }.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.fillMaxSize()) {
                    items(eps.filter { it.season == cur }, key = { it.id }) { e ->
                        val seen = Config.resumePosition("ep:${e.id}")
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).background(Brand.Card, Brand.Small)
                                .clickable { state.playEpisode(s, e) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RemoteImage(e.image ?: s.cover, e.title, Modifier.size(width = 140.dp, height = 80.dp).clip(Brand.Small), contentScale = ContentScale.Crop)
                            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                                Text("${e.number}. ${e.title}", color = Brand.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (e.plot.isNotBlank()) Text(e.plot, color = Brand.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (seen > 5_000) Text("Continuar viendo", color = Brand.Red, fontSize = 12.sp)
                            }
                            Icon(Icons.Filled.PlayArrow, "Reproducir", tint = Brand.Red)
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Biblioteca ----------------

@Composable
fun LibraryScreen(state: AppState) {
    LaunchedEffect(Unit) { if (state.anyXtream) state.ensureVod() }
    var openMovie by remember { mutableStateOf<Movie?>(null) }
    var openSeries by remember { mutableStateOf<Series?>(null) }
    val os = openSeries
    if (os != null) { SeriesDetail(state, os) { openSeries = null }; return }
    val favMovies = state.movies.filter { it.id in state.favoriteMovies }
    val favSeries = state.series.filter { it.id in state.favoriteSeries }
    val favChannels = state.channels.filter { it.id in state.favorites }
    if (favMovies.isEmpty() && favSeries.isEmpty() && favChannels.isEmpty()) {
        Empty("Tu Biblioteca está vacía", "Marca canales, películas o series con la estrella para guardarlos aquí.")
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        if (favChannels.isNotEmpty()) {
            item { Text("Canales", color = Brand.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp)) }
            items(favChannels, key = { "c" + it.id }) { ch -> ChannelRow(state, ch, favChannels) }
        }
        if (favMovies.isNotEmpty()) {
            item { Text("Películas", color = Brand.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp)) }
            item {
                LazyRow { items(favMovies, key = { it.id }) { m -> Box(Modifier.width(160.dp)) { Poster(m.poster, m.name, m.rating, true) { openMovie = m } } } }
            }
        }
        if (favSeries.isNotEmpty()) {
            item { Text("Series", color = Brand.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp)) }
            item {
                LazyRow { items(favSeries, key = { it.id }) { s -> Box(Modifier.width(160.dp)) { Poster(s.cover, s.name, s.rating, true) { openSeries = s } } } }
            }
        }
    }
    openMovie?.let { m -> MovieDialog(state, m) { openMovie = null } }
}

// ---------------- Búsqueda ----------------

@Composable
fun SearchScreen(state: AppState) {
    var q by remember { mutableStateOf("") }
    var openMovie by remember { mutableStateOf<Movie?>(null) }
    var openSeries by remember { mutableStateOf<Series?>(null) }
    LaunchedEffect(Unit) { if (state.anyXtream) state.ensureVod() }
    val os = openSeries
    if (os != null) { SeriesDetail(state, os) { openSeries = null }; return }
    val chans = remember(q, state.channels) { if (q.length < 2) emptyList() else state.channels.filter { it.display.contains(q, true) }.take(60) }
    val movies = remember(q, state.movies) { if (q.length < 2) emptyList() else state.visibleMovies.filter { it.name.contains(q, true) }.take(40) }
    val series = remember(q, state.series) { if (q.length < 2) emptyList() else state.visibleSeries.filter { it.name.contains(q, true) }.take(40) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        SearchBox(q, { q = it }, "Buscar canales, películas y series", Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        if (q.length < 2) { Empty("Buscar", "Escribe al menos 2 letras."); return@Column }
        LazyColumn(Modifier.fillMaxSize()) {
            if (chans.isNotEmpty()) item { Text("Canales (${chans.size})", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(8.dp)) }
            items(chans, key = { "c" + it.id }) { ch -> ChannelRow(state, ch, chans) }
            if (movies.isNotEmpty()) {
                item { Text("Películas (${movies.size})", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(8.dp)) }
                item { LazyRow { items(movies, key = { "m" + it.id }) { m -> Box(Modifier.width(150.dp)) { Poster(m.poster, m.name, m.rating, m.id in state.favoriteMovies) { openMovie = m } } } } }
            }
            if (series.isNotEmpty()) {
                item { Text("Series (${series.size})", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(8.dp)) }
                item { LazyRow { items(series, key = { "s" + it.id }) { s -> Box(Modifier.width(150.dp)) { Poster(s.cover, s.name, s.rating, s.id in state.favoriteSeries) { openSeries = s } } } } }
            }
            if (chans.isEmpty() && movies.isEmpty() && series.isEmpty()) item { Empty("Sin resultados", "No encontramos \"$q\".") }
        }
    }
    openMovie?.let { m -> MovieDialog(state, m) { openMovie = null } }
}
