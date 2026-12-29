/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val FAV = "__fav"
private const val ALL = "__all"

// ---------------- Piezas comunes ----------------

/** Grupos de la lista: el elegido va con una marca roja al costado, como en Android. */
@Composable
private fun CategoryColumn(items: List<Triple<String, String, Boolean>>, selected: String, onSelect: (String) -> Unit) {
    var filter by remember { mutableStateOf("") }
    val lista = rememberLazyListState()
    LaunchedEffect(Unit) { val i = items.indexOfFirst { it.first == selected }; if (i > 6) lista.scrollToItem(i - 4) }
    Column(Modifier.width(256.dp).fillMaxHeight().background(Brand.Surface.copy(alpha = 0.55f)).padding(top = 18.dp)) {
        SearchBox(filter, { filter = it }, "Buscar grupo", Modifier.fillMaxWidth().padding(horizontal = 14.dp))
        Spacer(Modifier.height(10.dp))
        LazyColumn(state = lista, contentPadding = PaddingValues(bottom = 16.dp)) {
            items(items.filter { filter.isBlank() || it.second.contains(filter, ignoreCase = true) }, key = { it.first }) { (id, name, locked) ->
                val on = id == selected
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 1.dp).height(40.dp)
                        .tocable(Brand.Small, if (on) Brand.CardHi else Color.Transparent, if (on) Brand.CardHi else Brand.Card, borde = false) { onSelect(id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(4.dp).height(22.dp).clip(Pildora).background(if (on) Brand.Red else Color.Transparent))
                    Text(
                        name, color = if (on) Color.White else Color(0xFFC4C7CF), fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    if (locked) Icon(Icons.Filled.Lock, "Bloqueada", tint = Brand.Muted, modifier = Modifier.padding(end = 10.dp).size(16.dp))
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
fun ChannelRow(state: AppState, ch: Channel, queue: List<Channel>, activo: Boolean = false, onHover: (() -> Unit)? = null) {
    val programs = state.programsFor(ch)
    val now = ahora()
    val cur = programs.firstOrNull { it.start <= now && it.end > now }
    val next = programs.firstOrNull { it.start > now }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).height(72.dp)
            .tocable(fondo = if (activo) Brand.CardHi else Brand.Card, onHover = onHover) { state.playChannel(ch, queue) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(34.dp).clip(Pildora).background(if (activo) Brand.Red else Color.Transparent))
        Text(ch.number.toString(), color = Brand.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(58.dp).padding(start = 12.dp))
        ChannelLogo(ch, Modifier.size(width = 72.dp, height = 48.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ch.display, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (ch.variants.size > 1) Text("${ch.variants.size} calidades", color = Brand.Muted, fontSize = 11.sp,
                    modifier = Modifier.padding(start = 10.dp).clip(Pildora).background(Color(0x1FFFFFFF)).padding(horizontal = 8.dp, vertical = 1.dp))
            }
            if (cur != null) Text(cur.title, color = Color(0xFFD0D3DA), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (cur != null) Column(Modifier.width(230.dp).padding(horizontal = 14.dp)) {
            Row {
                Text("${hhmm(cur.start)} a ${hhmm(cur.end)}", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("${(cur.end - now + 59_999) / 60_000} min", color = Brand.Muted, fontSize = 12.sp)
            }
            Avance(cur.avance(now), Modifier.fillMaxWidth().padding(vertical = 5.dp).height(3.dp))
            if (next != null) Text("Luego: ${next.title}", color = Brand.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val fav = ch.id in state.favorites
        IconButton(onClick = { state.toggleFavorite(ch.id) }) {
            Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorito", tint = if (fav) Brand.Red else Brand.Muted)
        }
        Spacer(Modifier.width(8.dp))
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
    if (all.isEmpty()) { Empty("No hay canales", "Usa Más, Actualizar lista, o revisa Ajustes → Proveedores."); return }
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
    var modo by remember { mutableStateOf(Config.str("liveModo", "lista")) }
    var apuntado by remember { mutableStateOf<Channel?>(null) }
    val destacado = apuntado?.takeIf { c -> shown.any { it.id == c.id } } ?: shown.firstOrNull { it.id == Config.lastChannel } ?: shown.firstOrNull()
    Row(Modifier.fillMaxSize()) {
        CategoryColumn(cats, effective) { id ->
            if (state.isLocked(id)) askPin = id else { selected = id; apuntado = null; Config.setStr("lastLiveCategory", id) }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 22.dp, end = 26.dp)) {
            if (destacado != null) CabeceraCanal(state, destacado, shown)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cats.firstOrNull { it.first == effective }?.second?.removePrefix("★ ") ?: "", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                SearchBox(query, { query = it }, "Buscar canal", Modifier.width(250.dp))
                Spacer(Modifier.width(12.dp))
                Pestanas(listOf("lista" to "Lista", "guia" to "Guía"), modo) { modo = it; Config.setStr("liveModo", it) }
            }
            when {
                modo == "guia" && !Licencia.completa -> LicenciaPage()
                shown.isEmpty() -> Empty("Sin canales aquí", if (effective == FAV) "Marca canales con la estrella para verlos aquí." else "Prueba con otro grupo o con otra palabra.")
                modo == "guia" -> GuideGrid(state, shown, destacado?.id) { apuntado = it }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(shown, key = { it.id }) { ch -> ChannelRow(state, ch, shown, ch.id == destacado?.id) { apuntado = ch } }
                }
            }
        }
    }
    askPin?.let { id ->
        PinDialog("Categoría bloqueada", onOk = { state.unlocked = state.unlocked + id; selected = id; askPin = null }, onDismiss = { askPin = null })
    }
}

/** Arriba de TV en vivo: el canal que se está apuntando, qué dan ahora y qué viene. */
@Composable
private fun CabeceraCanal(state: AppState, ch: Channel, queue: List<Channel>) {
    val now = ahora()
    val programs = state.programsFor(ch)
    val cur = programs.firstOrNull { it.start <= now && it.end > now }
    val next = programs.filter { it.start > now }.take(2)
    val tono = colorDe(ch.display)
    Row(Modifier.fillMaxWidth().padding(top = 18.dp).height(188.dp)) {
        Box(
            Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(Brand.Shape)
                .background(Brush.linearGradient(listOf(tono.copy(alpha = 0.75f), Color(0xFF14161B))))
                .tocable(encima = Color(0x1FFFFFFF)) { state.playChannel(ch, queue) },
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(ch.logo, ch.display, Modifier.fillMaxSize().padding(34.dp), max = 420) {
                Text(iniciales(ch.display), color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.align(Alignment.TopStart).padding(10.dp).clip(Pildora).background(Color(0xB3000000)).padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(Pildora).background(Brand.Red)); Spacer(Modifier.width(6.dp))
                Text("EN VIVO", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 26.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(ch.display, color = Color.White, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Reloj()
            }
            if (cur != null) {
                Text("${hhmm(cur.start)} a ${hhmm(cur.end)}   ${cur.title}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                Avance(cur.avance(now), Modifier.fillMaxWidth(0.8f).padding(vertical = 8.dp).height(4.dp), 4.dp)
                next.forEach { Text("${hhmm(it.start)}   ${it.title}", color = Brand.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            } else Text("La guía no trae información de este canal.", color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Boton("Ver ahora", Icons.Filled.PlayArrow) { state.playChannel(ch, queue) }
                val fav = ch.id in state.favorites
                BotonRedondo(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorito", if (fav) Brand.Red else Color.White) { state.toggleFavorite(ch.id) }
            }
        }
    }
}

// ---------------- Mi historial ----------------

@Composable
fun MyViewScreen(state: AppState) {
    LaunchedEffect(Unit) { if (state.anyXtream) state.ensureVod() }
    if (state.history.isEmpty()) { Empty("Aún no hay nada en tu historial", "Aquí aparece lo último que viste: canales, películas y series."); return }
    Column(Modifier.fillMaxSize().padding(horizontal = Margen)) {
        Encabezado("Mi historial") { TextButton(onClick = { state.clearHistory() }) { Text("Borrar historial", color = Brand.Muted) } }
        LazyVerticalGrid(GridCells.Adaptive(280.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(state.history, key = { it.optString("key") }) { h -> HistoryCard(state, h, Modifier.fillMaxWidth()) }
        }
    }
}

/** Título de una sección, con lo que haga falta a la derecha. */
@Composable
fun Encabezado(titulo: String, derecha: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        derecha()
    }
}

// ---------------- Películas ----------------

enum class Sort(val label: String) { PROVIDER("Normal"), NEWEST("Recientes"), OLDEST("Antiguas"), TITLE("A-Z") }

@Composable
fun MoviesScreen(state: AppState) {
    LaunchedEffect(Unit) { state.ensureVod() }
    var selected by remember { mutableStateOf(ALL) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.PROVIDER) }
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
            Toolbar(cats.firstOrNull { it.first == selected }?.second?.removePrefix("★ ") ?: "", query, { query = it }, "Buscar película", sort) { sort = it }
            LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 26.dp, end = 26.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(shown, key = { it.id }) { m -> Poster(m.poster, m.name, m.rating, m.id in state.favoriteMovies) { state.ficha = Ficha.Pelicula(m) } }
            }
        }
    }
    askPin?.let { id -> PinDialog("Categoría bloqueada", onOk = { state.unlocked = state.unlocked + id; selected = id; askPin = null }, onDismiss = { askPin = null }) }
}

@Composable
private fun Toolbar(titulo: String, query: String, onQuery: (String) -> Unit, hint: String, sort: Sort, onSort: (Sort) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(titulo, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        SearchBox(query, onQuery, hint, Modifier.width(240.dp))
        Pestanas(Sort.entries.map { it to it.label }, sort, onSort)
    }
}

// ---------------- Series ----------------

@Composable
fun SeriesScreen(state: AppState) {
    LaunchedEffect(Unit) { state.ensureVod() }
    var selected by remember { mutableStateOf(ALL) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.PROVIDER) }
    var askPin by remember { mutableStateOf<String?>(null) }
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
            Toolbar(cats.firstOrNull { it.first == selected }?.second?.removePrefix("★ ") ?: "", query, { query = it }, "Buscar serie", sort) { sort = it }
            LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 26.dp, end = 26.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(shown, key = { it.id }) { s -> Poster(s.cover, s.name, s.rating, s.id in state.favoriteSeries) { state.ficha = Ficha.Serie(s) } }
            }
        }
    }
    askPin?.let { id -> PinDialog("Categoría bloqueada", onOk = { state.unlocked = state.unlocked + id; selected = id; askPin = null }, onDismiss = { askPin = null }) }
}

// ---------------- Biblioteca ----------------

@Composable
fun LibraryScreen(state: AppState) {
    LaunchedEffect(Unit) { if (state.anyXtream) state.ensureVod() }
    val favMovies = state.movies.filter { it.id in state.favoriteMovies }
    val favSeries = state.series.filter { it.id in state.favoriteSeries }
    val favChannels = state.channels.filter { it.id in state.favorites }
    if (favMovies.isEmpty() && favSeries.isEmpty() && favChannels.isEmpty()) {
        Empty("Tu Biblioteca está vacía", "Marca canales, películas o series con la estrella para guardarlos aquí.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Box(Modifier.padding(horizontal = Margen)) { Encabezado("Biblioteca") } }
        filaMovies("Películas", favMovies, state)
        filaSeries("Series", favSeries, state)
        if (favChannels.isNotEmpty()) {
            item { TituloFila("Canales") }
            items(favChannels, key = { "c" + it.id }) { ch -> Box(Modifier.padding(horizontal = Margen)) { ChannelRow(state, ch, favChannels) } }
        }
    }
}

private fun LazyListScope.filaMovies(titulo: String, lista: List<Movie>, state: AppState) {
    if (lista.isNotEmpty()) item(key = "fm") {
        Fila(titulo) { items(lista, key = { it.id }) { m -> Poster(m.poster, m.name, m.rating, m.id in state.favoriteMovies, Modifier.width(152.dp)) { state.ficha = Ficha.Pelicula(m) } } }
    }
}

private fun LazyListScope.filaSeries(titulo: String, lista: List<Series>, state: AppState) {
    if (lista.isNotEmpty()) item(key = "fs") {
        Fila(titulo) { items(lista, key = { it.id }) { s -> Poster(s.cover, s.name, s.rating, s.id in state.favoriteSeries, Modifier.width(152.dp)) { state.ficha = Ficha.Serie(s) } } }
    }
}

// ---------------- Búsqueda ----------------

@Composable
fun SearchScreen(state: AppState) {
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { if (state.anyXtream) state.ensureVod() }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val chans = remember(q, state.channels) { if (q.length < 2) emptyList() else state.channels.filter { it.display.contains(q, true) && !state.isLocked(it.categoryId) }.take(60) }
    val movies = remember(q, state.movies) { if (q.length < 2) emptyList() else state.visibleMovies.filter { it.name.contains(q, true) && !state.isLocked(it.categoryId) }.take(40) }
    val series = remember(q, state.series) { if (q.length < 2) emptyList() else state.visibleSeries.filter { it.name.contains(q, true) && !state.isLocked(it.categoryId) }.take(40) }
    Column(Modifier.fillMaxSize()) {
        SearchBox(q, { q = it }, "Buscar canales, películas y series", Modifier.fillMaxWidth().padding(horizontal = Margen, vertical = 24.dp).focusRequester(foco), grande = true)
        when {
            q.length < 2 -> Empty("¿Qué quieres ver?", "Escribe al menos 2 letras de un canal, una película o una serie.")
            chans.isEmpty() && movies.isEmpty() && series.isEmpty() -> Empty("Sin resultados", "No encontramos \"$q\" en tus listas.")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                filaMovies("Películas (${movies.size})", movies, state)
                filaSeries("Series (${series.size})", series, state)
                if (chans.isNotEmpty()) item { TituloFila("Canales (${chans.size})") }
                items(chans, key = { "c" + it.id }) { ch -> Box(Modifier.padding(horizontal = Margen)) { ChannelRow(state, ch, chans) } }
            }
        }
    }
}
