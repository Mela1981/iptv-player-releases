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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Page { HUB, PROVIDERS, DISPLAY, GUIDE, CHANNELS, CATEGORIES, PARENTAL, PROFILES, DIAGNOSTICS, LICENCIA, ABOUT }

/** Ajustes: las mismas tarjetas que la app Android, en el mismo orden. */
@Composable
fun SettingsHub(state: AppState) {
    var page by remember { mutableStateOf(Page.HUB) }
    androidx.compose.runtime.LaunchedEffect(state.abrirLicencia) { if (state.abrirLicencia) { page = Page.LICENCIA; state.abrirLicencia = false } }
    if (page != Page.HUB) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondo(Icons.AutoMirrored.Filled.ArrowBack, "Volver", fondo = Brand.Card, lado = 38.dp) { page = Page.HUB }
                Text("Ajustes", color = Brand.Muted, modifier = Modifier.padding(start = 12.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (page) {
                    Page.PROVIDERS -> ProvidersPage(state)
                    Page.DISPLAY -> DisplayPage(state)
                    Page.GUIDE -> GuidePage(state)
                    Page.CHANNELS -> ChannelsPage(state)
                    Page.CATEGORIES -> CategoriesPage(state)
                    Page.PARENTAL -> ParentalPage(state)
                    Page.PROFILES -> ProfilesPage(state)
                    Page.DIAGNOSTICS -> DiagnosticsPage(state)
                    Page.LICENCIA -> LicenciaPage()
                    Page.ABOUT -> AboutPage(state)
                    Page.HUB -> Unit
                }
            }
        }
        return
    }
    val entries = listOf(
        Triple(Icons.Filled.Dns, "Proveedores" to "Agrega, quita y vuelve a probar tus fuentes IPTV", Page.PROVIDERS),
        Triple(Icons.Filled.Tune, "Pantalla y reproducción" to "Modo de canales, búfer, subtítulos, formato y tamaño", Page.DISPLAY),
        Triple(Icons.Filled.LiveTv, "Guía de TV" to "Fuentes de guía y feeds XMLTV gratuitos", Page.GUIDE),
        Triple(Icons.Filled.GridView, "Canales" to "Oculta canales individuales o márcalos como favoritos", Page.CHANNELS),
        Triple(Icons.Filled.Folder, "Categorías" to "Ocultar o reordenar categorías de TV, series y películas", Page.CATEGORIES),
        Triple(Icons.Filled.Lock, "Control parental" to "Bloqueo con PIN y ocultar categorías para adultos", Page.PARENTAL),
        Triple(Icons.Filled.People, "Perfiles" to "¿Quién está viendo? Cada perfil con sus favoritos e historial", Page.PROFILES),
        Triple(Icons.Filled.Speed, "Diagnóstico de reproducción" to "Revisa tu conexión y la respuesta de tu proveedor", Page.DIAGNOSTICS),
        Triple(Icons.Filled.VerifiedUser, "Licencia" to LicenciaRules.describir(Licencia.guardada, System.currentTimeMillis(), Licencia.gratisRestante), Page.LICENCIA),
        Triple(Icons.Filled.Info, "Acerca de" to "Versión, actualizaciones, licencia y ID del equipo", Page.ABOUT),
    )
    Column(Modifier.fillMaxSize().padding(horizontal = Margen)) {
        Encabezado("Ajustes")
        LazyVerticalGrid(GridCells.Adaptive(360.dp), Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(entries) { (icon, texts, target) ->
                Row(Modifier.fillMaxWidth().height(104.dp).tocable(fondo = Brand.Card) { page = target }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(50.dp).background(Color(0x24E10600), Brand.Shape), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color(0xFFFF4A42), modifier = Modifier.size(27.dp)) }
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(texts.first, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(texts.second, color = Brand.Muted, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---------------- Piezas ----------------

@Composable
private fun PageColumn(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp).widthIn(max = 1000.dp)) {
        Text(title, color = Brand.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        content()
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(Brand.Card, Brand.Shape).padding(18.dp)) { content() }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, color = Brand.Text, fontSize = 15.sp)
            if (subtitle.isNotBlank()) Text(subtitle, color = Brand.Muted, fontSize = 13.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Red, checkedThumbColor = Color.White))
    }
}

@Composable
private fun <T> ChoiceRow(title: String, subtitle: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, color = Brand.Text, fontSize = 15.sp)
        if (subtitle.isNotBlank()) Text(subtitle, color = Brand.Muted, fontSize = 13.sp)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, l) ->
                Text(l, color = if (v == selected) Color.White else Brand.Muted, fontSize = 14.sp,
                    modifier = Modifier.background(if (v == selected) Brand.Red else Brand.CardHi, Brand.Small).clickable { onSelect(v) }.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun RedButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) { Text(label) }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, color = Brand.Muted, modifier = Modifier.width(200.dp))
        Text(value, color = Brand.Text)
    }
}

// ---------------- Proveedores ----------------

@Composable
private fun ProvidersPage(state: AppState) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SourceConfig?>(null) }
    var confirmDelete by remember { mutableStateOf<SourceConfig?>(null) }
    var testResult by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val scope = rememberCoroutineScope()
    PageColumn("Proveedores") {
        if (adding || editing != null) {
            Card {
                Text(if (editing != null) "Editar proveedor" else "Agregar proveedor", color = Brand.Red, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                SourceForm(
                    existing = editing,
                    onDone = { src -> if (editing != null) state.updateSource(src) else state.addSource(src); adding = false; editing = null },
                    onCancel = { adding = false; editing = null },
                )
            }
        } else {
            RedButton("Agregar proveedor") { adding = true }
            Spacer(Modifier.height(12.dp))
        }
        state.sources.forEach { src ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(src.label, color = Brand.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        val where = if (src.type == SourceType.XTREAM) "Xtream · ${src.server.substringAfter("//").substringBefore('/')}" else "M3U"
                        Text(where + if (!src.enabled) " · apagado" else "", color = Brand.Muted, fontSize = 13.sp)
                        state.accounts[src.id]?.let { acc ->
                            if (acc.expiresMillis > 0) Text("Vence el " + java.text.SimpleDateFormat("dd/MM/yyyy").format(java.util.Date(acc.expiresMillis)), color = Brand.Muted, fontSize = 13.sp)
                        }
                        testResult[src.id]?.let { Text(it, color = if (it.startsWith("✓")) Brand.Green else Color(0xFFFF8A80), fontSize = 13.sp) }
                    }
                    Switch(src.enabled, { state.setSourceEnabled(src, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Red))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    TextButton(onClick = {
                        testResult = testResult + (src.id to "Probando…")
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                runCatching {
                                    val t0 = System.currentTimeMillis()
                                    val c = Catalog(src)
                                    if (src.type == SourceType.XTREAM) c.account() else c.liveChannels()
                                    "✓ Responde en ${System.currentTimeMillis() - t0} ms"
                                }.getOrElse { "✗ ${it.message}" }
                            }
                            testResult = testResult + (src.id to r)
                        }
                    }) { Text("Volver a probar", color = Brand.Red) }
                    TextButton(onClick = { editing = src }) { Text("Editar", color = Brand.Text) }
                    TextButton(onClick = { confirmDelete = src }) { Text("Quitar", color = Color(0xFFFF8A80)) }
                }
            }
        }
    }
    confirmDelete?.let { src ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Brand.Card,
            title = { Text("¿Quitar ${src.label}?", color = Brand.Text) },
            text = { Text("Se borran sus canales, películas y series de esta app. Puedes volver a agregarlo cuando quieras.", color = Brand.Muted) },
            confirmButton = { RedButton("Quitar") { state.removeSource(src.id); confirmDelete = null } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar", color = Brand.Muted) } },
        )
    }
}

// ---------------- Pantalla y reproducción ----------------

@Composable
private fun DisplayPage(state: AppState) {
    var mode by remember { mutableStateOf(Config.str("playlistMode", "merged")) }
    var buffer by remember { mutableStateOf(Config.int("buffer", 1500)) }
    var format by remember { mutableStateOf(Config.liveFormat) }
    var subs by remember { mutableStateOf(Config.bool("subtitles", false)) }
    var resume by remember { mutableStateOf(Config.bool("resumeLast", false)) }
    var invert by remember { mutableStateOf(Config.bool("invertKeys", false)) }
    var sw by remember { mutableStateOf(Config.bool("swDecoder", false)) }
    var scale by remember { mutableStateOf(Config.int("uiScale", 100)) }
    PageColumn("Pantalla y reproducción") {
        Card {
            ChoiceRow("Modo de mostrar canales",
                "Elige si mantener todos los canales y categorías tal como vienen en tu lista, o juntar las calidades (HD/SD/FHD) en un solo canal con el nombre limpio.",
                listOf("merged" to "Unida y ordenada", "original" to "Lista original"), mode) { mode = it; Config.setStr("playlistMode", it); state.touchSettings() }
            ChoiceRow("Tamaño de la interfaz", "Se aplica al instante.", listOf(90 to "Pequeño", 100 to "Normal", 115 to "Grande", 130 to "Muy grande"), scale) { scale = it; Config.setInt("uiScale", it); state.touchSettings() }
        }
        Card {
            ChoiceRow("Búfer de reproducción",
                "Cuánto video guarda el reproductor en memoria. Uno más grande aguanta mejor una mala conexión; uno más pequeño arranca antes. Se aplica la próxima vez que abras un canal.",
                listOf(800 to "Pequeño", 1500 to "Normal", 3000 to "Grande", 6000 to "Muy grande"), buffer) { buffer = it; Config.setInt("buffer", it) }
            ChoiceRow("Formato de transmisión en vivo", "MPEG-TS suele arrancar más rápido. Cambiarlo recarga la lista.",
                listOf("ts" to "MPEG-TS", "m3u8" to "HLS"), format) { format = it; Config.liveFormat = it; state.refreshLive() }
            ToggleRow("Mostrar subtítulos cuando estén disponibles", "Mientras ves contenido, el botón Subtítulos del reproductor te permite elegir una pista o desactivarlos.", subs) { subs = it; Config.setBool("subtitles", it) }
            ToggleRow("Reanudar el último canal al iniciar", "Abre la app directamente en el canal que estabas viendo.", resume) { resume = it; Config.setBool("resumeLast", it) }
            ToggleRow("Invertir botones de cambio de canal", "Intercambia la dirección de Canal + y Canal − (flechas arriba y abajo).", invert) { invert = it; Config.setBool("invertKeys", it) }
            ToggleRow("Preferir el decodificador por software", "Para equipos cuyo video se traba o muestra imagen verde. Usa más procesador. Se aplica al abrir el próximo canal.", sw) { sw = it; Config.setBool("swDecoder", it) }
        }
        Card {
            Text("Atajos de teclado en el reproductor", color = Brand.Text, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("↑ ↓ cambian de canal · ← → retroceden o avanzan 10 s · Espacio pausa · F o doble clic: pantalla completa · L lista de canales · M silencio · Esc volver", color = Brand.Muted, fontSize = 13.sp)
        }
    }
}

// ---------------- Guía de TV ----------------

@Composable
private fun GuidePage(state: AppState) {
    var feeds by remember { mutableStateOf(Config.epgFeeds) }
    var provider by remember { mutableStateOf(Config.bool("providerEpg", true)) }
    PageColumn("Guía de TV") {
        Text("La guía de tu proveedor se usa automáticamente. Si está vacía (muchas lo están), activa una guía gratuita para tu país y los canales se emparejarán con ella por nombre.", color = Brand.Muted)
        Spacer(Modifier.height(12.dp))
        Card {
            ToggleRow("Guía del proveedor", "Programa actual y siguiente que entrega tu proveedor para cada canal.", provider) { provider = it; Config.setBool("providerEpg", it); state.touchSettings() }
        }
        Card {
            Text("Guías gratuitas (epgshare01)", color = Brand.Red, fontWeight = FontWeight.Bold)
            Epg.feeds.keys.forEach { name ->
                val on = name in feeds
                ToggleRow(name, Epg.feedStatus[name] ?: if (on) "Se descarga al actualizar" else "", on) {
                    feeds = if (it) feeds + name else feeds - name
                    Config.epgFeeds = feeds
                }
            }
            Spacer(Modifier.height(10.dp))
            RedButton("Actualizar guía ahora") { state.loadEpg(true) }
        }
    }
}

// ---------------- Canales ----------------

@Composable
private fun ChannelsPage(state: AppState) {
    var q by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(Config.hiddenChannels) }
    val all = remember(state.settingsVersion, state.loadingLive) { state.liveCategories().associate { it.id to it.name } }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Text("Canales", color = Brand.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Oculta canales individuales o márcalos como favoritos. Los ocultos no aparecen en TV en vivo ni en la búsqueda.", color = Brand.Muted)
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchBox(q, { q = it }, "Buscar canal", Modifier.width(360.dp))
            Spacer(Modifier.width(16.dp))
            Text("${hidden.size} ocultos", color = Brand.Muted)
            if (hidden.isNotEmpty()) TextButton(onClick = { hidden = emptySet(); Config.hiddenChannels = hidden; state.touchSettings() }) { Text("Mostrar todos", color = Brand.Red) }
        }
        val list = remember(q, state.loadingLive, state.sources) {
            state.rawChannelList().filter { q.isBlank() || it.name.contains(q, true) }.take(800)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { ch ->
                val isHidden = ch.id in hidden
                val fav = ch.id in state.favorites
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(Brand.Card, Brand.Small).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(ch, Modifier.size(width = 52.dp, height = 36.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(ch.name, color = if (isHidden) Brand.Muted else Brand.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(all[ch.categoryId] ?: "", color = Brand.Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    IconButton(onClick = { state.toggleFavorite(ch.id) }) { Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorito", tint = if (fav) Brand.Red else Brand.Muted) }
                    IconButton(onClick = {
                        hidden = if (isHidden) hidden - ch.id else hidden + ch.id
                        Config.hiddenChannels = hidden; state.touchSettings()
                    }) { Icon(if (isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Ocultar", tint = if (isHidden) Brand.Red else Brand.Muted) }
                }
            }
        }
    }
}

// ---------------- Categorías ----------------

@Composable
private fun CategoriesPage(state: AppState) {
    var kind by remember { mutableStateOf(Kind.LIVE) }
    var hidden by remember(kind) { mutableStateOf(Config.hiddenCategories(kind)) }
    var order by remember(kind, state.loadingLive, state.loadingVod) {
        val saved = Config.categoryOrder(kind)
        val all = state.allCategories(kind)
        val idx = saved.withIndex().associate { it.value to it.index }
        mutableStateOf(all.withIndex().sortedBy { (i, c) -> idx[c.id] ?: (100_000 + i) }.map { it.value })
    }
    fun saveOrder(l: List<Category>) { order = l; Config.setCategoryOrder(kind, l.map { it.id }); state.touchSettings() }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Text("Categorías", color = Brand.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Ocultar o reordenar categorías de TV, series y películas. Las flechas cambian el orden.", color = Brand.Muted)
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Kind.LIVE to "TV en vivo", Kind.MOVIES to "Películas", Kind.SERIES to "Series").forEach { (k, l) ->
                Text(l, color = if (k == kind) Color.White else Brand.Muted,
                    modifier = Modifier.background(if (k == kind) Brand.Red else Brand.Card, Brand.Small).clickable { kind = k; if (k != Kind.LIVE) state.ensureVod() }.padding(horizontal = 14.dp, vertical = 8.dp))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { Config.setCategoryOrder(kind, emptyList()); order = state.allCategories(kind); state.touchSettings() }) { Text("Orden del proveedor", color = Brand.Red) }
        }
        if (order.isEmpty()) Empty("Sin categorías", "Carga primero la lista (Actualizar).")
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(order, key = { _, c -> c.id }) { i, c ->
                val isHidden = c.id in hidden
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(Brand.Card, Brand.Small).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, color = if (isHidden) Brand.Muted else Brand.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { if (i > 0) saveOrder(order.toMutableList().apply { add(i - 1, removeAt(i)) }) }) { Icon(Icons.Filled.ArrowUpward, "Subir", tint = Brand.Muted) }
                    IconButton(onClick = { if (i < order.size - 1) saveOrder(order.toMutableList().apply { add(i + 1, removeAt(i)) }) }) { Icon(Icons.Filled.ArrowDownward, "Bajar", tint = Brand.Muted) }
                    IconButton(onClick = {
                        hidden = if (isHidden) hidden - c.id else hidden + c.id
                        Config.setHiddenCategories(kind, hidden); state.touchSettings()
                    }) { Icon(if (isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Ocultar", tint = if (isHidden) Brand.Red else Brand.Muted) }
                }
            }
        }
    }
}

// ---------------- Control parental ----------------

@Composable
private fun ParentalPage(state: AppState) {
    var pin by remember { mutableStateOf(Config.parentalPin) }
    var newPin by remember { mutableStateOf("") }
    var hideAdult by remember { mutableStateOf(Config.bool("hideAdult", false)) }
    var locked by remember { mutableStateOf(Config.lockedCategories) }
    var unlockedHere by remember { mutableStateOf(pin.isBlank()) }
    var askPin by remember { mutableStateOf(false) }
    PageColumn("Control parental") {
        if (pin.isNotBlank() && !unlockedHere) {
            Text("Esta sección está protegida con PIN.", color = Brand.Muted)
            Spacer(Modifier.height(10.dp))
            RedButton("Ingresar PIN") { askPin = true }
        } else {
            Card {
                Text(if (pin.isBlank()) "Crea un PIN de 4 a 8 números" else "Cambiar o quitar el PIN", color = Brand.Text, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit).take(8) }, label = { Text("Nuevo PIN") }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, cursorColor = Brand.Red), modifier = Modifier.width(220.dp))
                    Spacer(Modifier.width(12.dp))
                    RedButton("Guardar PIN") { if (newPin.length >= 4) { pin = newPin; Config.parentalPin = newPin; newPin = ""; state.touchSettings() } }
                    if (pin.isNotBlank()) TextButton(onClick = { pin = ""; Config.parentalPin = ""; state.touchSettings() }) { Text("Quitar PIN", color = Color(0xFFFF8A80)) }
                }
            }
            Card {
                ToggleRow("Ocultar categorías para adultos", "Las categorías con nombres como \"Adultos\", \"XXX\" o \"+18\" no aparecen en ninguna parte.", hideAdult) {
                    hideAdult = it; Config.setBool("hideAdult", it); state.touchSettings()
                }
            }
            Card {
                Text("Categorías bloqueadas con PIN", color = Brand.Text, fontWeight = FontWeight.Bold)
                Text(if (pin.isBlank()) "Crea un PIN para poder bloquear categorías." else "Al abrir una categoría bloqueada se pide el PIN.", color = Brand.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                (state.allCategories(Kind.LIVE) + state.allCategories(Kind.MOVIES) + state.allCategories(Kind.SERIES)).forEach { c ->
                    val on = c.id in locked
                    Row(Modifier.fillMaxWidth().clickable(enabled = pin.isNotBlank()) {
                        locked = if (on) locked - c.id else locked + c.id
                        Config.lockedCategories = locked; state.touchSettings()
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (on) Icons.Filled.Lock else Icons.Filled.LockOpen, null, tint = if (on) Brand.Red else Brand.Muted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(c.name, color = Brand.Text)
                    }
                }
            }
        }
    }
    if (askPin) PinDialog("Control parental", onOk = { unlockedHere = true; askPin = false }, onDismiss = { askPin = false })
}

// ---------------- Perfiles ----------------

@Composable
private fun ProfilesPage(state: AppState) {
    var profiles by remember { mutableStateOf(Config.profiles) }
    var name by remember { mutableStateOf("") }
    var askFor by remember { mutableStateOf<Profile?>(null) }
    var pinFor by remember { mutableStateOf<Profile?>(null) }
    var newPin by remember { mutableStateOf("") }
    PageColumn("Perfiles") {
        Text("Cada perfil tiene sus propios favoritos, historial (Mi vista) y posiciones de películas y series.", color = Brand.Muted)
        Spacer(Modifier.height(12.dp))
        profiles.forEach { p ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(Brand.Red, CircleShape), contentAlignment = Alignment.Center) { Text(p.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp))
                    Text(p.name + if (p.id == state.profileId) "  (en uso)" else "", color = Brand.Text, modifier = Modifier.weight(1f))
                    if (p.pin.isNotBlank()) Icon(Icons.Filled.Lock, "Con PIN", tint = Brand.Muted, modifier = Modifier.size(18.dp))
                    if (p.id != state.profileId) TextButton(onClick = { if (p.pin.isNotBlank()) askFor = p else state.switchProfile(p.id) }) { Text("Usar", color = Brand.Red) }
                    else TextButton(onClick = { newPin = ""; pinFor = p }) { Text(if (p.pin.isBlank()) "Poner PIN" else "Cambiar PIN", color = Brand.Text) }
                    if (profiles.size > 1 && p.id != state.profileId) IconButton(onClick = {
                        profiles = profiles.filter { it.id != p.id }; Config.profiles = profiles; Config.deleteProfileData(p.id)
                    }) { Icon(Icons.Filled.Delete, "Borrar", tint = Brand.Muted) }
                }
            }
        }
        Card {
            Text("Nuevo perfil", color = Brand.Text, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                OutlinedTextField(name, { name = it.take(20) }, label = { Text("Nombre") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, cursorColor = Brand.Red), modifier = Modifier.width(260.dp))
                Spacer(Modifier.width(12.dp))
                Button(onClick = {
                    if (name.isNotBlank() && Licencia.permite("Perfiles")) {
                        profiles = profiles + Profile("p" + System.currentTimeMillis().toString(36), name.trim())
                        Config.profiles = profiles; name = ""
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) { Icon(Icons.Filled.Add, null); Text("Agregar") }
            }
        }
    }
    askFor?.let { p -> PinDialog("PIN de ${p.name}", onOk = { state.switchProfile(p.id); askFor = null }, onDismiss = { askFor = null }, expected = p.pin) }
    pinFor?.let { p ->
        AlertDialog(
            onDismissRequest = { pinFor = null },
            containerColor = Brand.Card,
            title = { Text(if (p.pin.isBlank()) "PIN del perfil ${p.name}" else "Nuevo PIN (vacío = quitar)", color = Brand.Text) },
            text = {
                OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit).take(8) }, label = { Text("4 a 8 números") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, cursorColor = Brand.Red))
            },
            confirmButton = {
                Button(enabled = newPin.length >= 4 || (newPin.isEmpty() && p.pin.isNotBlank()), onClick = {
                    profiles = profiles.map { if (it.id == p.id) it.copy(pin = newPin) else it }
                    Config.profiles = profiles; pinFor = null
                }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Red)) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { pinFor = null }) { Text("Cancelar", color = Brand.Muted) } },
        )
    }
}

/** Pantalla "¿Quién está viendo?" al abrir la app (si hay más de un perfil). */
@Composable
fun ProfilePicker(state: AppState) {
    var askFor by remember { mutableStateOf<Profile?>(null) }
    askFor?.let { p -> PinDialog("PIN de ${p.name}", onOk = { state.switchProfile(p.id); askFor = null }, onDismiss = { askFor = null }, expected = p.pin) }
    Column(Modifier.fillMaxSize().background(Brand.Black), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("¿Quién está viendo?", color = Brand.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(34.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Config.profiles.forEach { p ->
                Column(Modifier.clickable { if (p.pin.isNotBlank()) askFor = p else state.switchProfile(p.id) }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(120.dp).background(if (p.id == state.profileId) Brand.Red else Brand.CardHi, Brand.Shape),
                        contentAlignment = Alignment.Center,
                    ) { Text(p.name.take(1).uppercase(), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(10.dp))
                    Text((if (p.pin.isNotBlank()) "🔒 " else "") + p.name, color = Brand.Text, fontSize = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(30.dp))
        TextButton(onClick = { state.showProfilePicker = false; state.tab = Tab.SETTINGS }) { Text("Administrar perfiles en Ajustes", color = Brand.Muted) }
    }
}

// ---------------- Diagnóstico ----------------

@Composable
private fun DiagnosticsPage(state: AppState) {
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PageColumn("Diagnóstico de reproducción") {
        Text("Revisa si el problema está en tu internet o en tu proveedor.", color = Brand.Muted)
        Spacer(Modifier.height(12.dp))
        RedButton(if (running) "Revisando…" else "Iniciar diagnóstico") {
            if (running) return@RedButton
            running = true; results = emptyList()
            scope.launch {
                val out = mutableListOf<String>()
                withContext(Dispatchers.IO) {
                    out += timed("Internet (google.com)") { Http.bytes("https://www.google.com/generate_204") != null }
                    out += timed("Servicio de licencias") { Http.bytes("https://licencias.mme.cl/") != null }
                    for (s in state.enabledSources) {
                        out += timed("Proveedor ${s.label}") { if (s.type == SourceType.XTREAM) Catalog(s).account() != null else Catalog(s).liveChannels().isNotEmpty() }
                    }
                    out += "Motor de video VLC: " + if (Vlc.ensure()) "listo" + (if (Vlc.bundledDir() != null) " (incluido)" else " (instalado en el PC)") else "no encontrado"
                }
                results = out; running = false
            }
        }
        Spacer(Modifier.height(12.dp))
        results.forEach { Text(it, color = if (it.contains("✓") || it.contains("listo")) Brand.Green else if (it.contains("✗") || it.contains("no encontrado")) Color(0xFFFF8A80) else Brand.Text, modifier = Modifier.padding(vertical = 3.dp)) }
        if (results.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            state.accounts.forEach { (id, acc) ->
                val s = state.sources.firstOrNull { it.id == id } ?: return@forEach
                if (acc != null) Text("${s.label}: conexiones permitidas ${acc.maxConnections.ifBlank { "?" }}", color = Brand.Muted)
            }
        }
    }
}

private fun timed(label: String, block: () -> Boolean): String {
    val t0 = System.currentTimeMillis()
    val ok = runCatching(block).getOrDefault(false)
    val ms = System.currentTimeMillis() - t0
    return if (ok) "✓ $label: responde en $ms ms" else "✗ $label: no responde"
}

// ---------------- Acerca de ----------------

@Composable
private fun AboutPage(state: AppState) {
    var checking by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    PageColumn("Acerca de MM IPTV") {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) { MmLogo(48.dp); Spacer(Modifier.width(12.dp)); Text("MM IPTV para Windows", color = Brand.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(10.dp))
            InfoLine("Versión", "MM IPTV ${Config.version}")
            InfoLine("ID del equipo", Config.deviceId)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RedButton(if (checking) "Buscando…" else "Buscar actualizaciones") {
                    checking = true
                    scope.launch {
                        val up = withContext(Dispatchers.IO) { Updates.check() }
                        state.updateAvailable = up
                        msg = if (up != null) "Hay una versión nueva: ${up.version}" else "Tienes la última versión"
                        checking = false
                    }
                }
                Spacer(Modifier.width(12.dp))
                msg?.let { Text(it, color = Brand.Muted) }
                state.updateAvailable?.let { up -> TextButton(onClick = { state.actualizar(up) }, enabled = Updates.progreso == null) { Text(if (Updates.falla == null && Updates.puedeSola(up)) "Actualizar ahora" else "Descargar", color = Brand.Red) } }
            }
        }
        Card {
            Text("Basado en OpenTV", color = Brand.Text, fontWeight = FontWeight.Bold)
            Text("Este programa es software libre: puedes redistribuirlo y/o modificarlo según los términos de la Licencia Pública General GNU (GPL) versión 3 o posterior. Se distribuye sin ninguna garantía.", color = Brand.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text("Reproducción con VLC (libVLC, LGPL 2.1).", color = Brand.Muted, fontSize = 13.sp)
        }
    }
}
