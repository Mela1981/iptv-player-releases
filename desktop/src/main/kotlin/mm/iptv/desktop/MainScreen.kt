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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date

fun Tab.icon(): ImageVector = when (this) {
    Tab.HOME -> Icons.Filled.Home
    Tab.LIVE -> Icons.Filled.LiveTv
    Tab.GUIDE -> Icons.Filled.CalendarViewWeek
    Tab.MY_VIEW -> Icons.Filled.History
    Tab.MOVIES -> Icons.Filled.Movie
    Tab.SERIES -> Icons.Filled.Tv
    Tab.LIBRARY -> Icons.Filled.VideoLibrary
    Tab.SEARCH -> Icons.Filled.Search
    Tab.SETTINGS -> Icons.Filled.Settings
}

private val railTabs = listOf(Tab.HOME, Tab.LIVE, Tab.GUIDE, Tab.MY_VIEW, Tab.MOVIES, Tab.SERIES, Tab.LIBRARY)

@Composable
fun MainScreen(state: AppState) {
    val xtream = state.anyXtream
    Row(Modifier.fillMaxSize().background(Brand.Black)) {
        // ---- Menú lateral (como la app en TV) ----
        Column(Modifier.width(230.dp).fillMaxHeight().background(Brand.Surface).padding(vertical = 18.dp)) {
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                MmLogo(36.dp)
                Spacer(Modifier.width(10.dp))
                Text("MM IPTV", color = Brand.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                if (Licencia.completa && LicenciaRules.esPro(Licencia.guardada, System.currentTimeMillis())) {
                    Spacer(Modifier.width(8.dp))
                    Text("PRO", Modifier.background(Color.White, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                        color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(22.dp))
            railTabs.filter { xtream || (it != Tab.MOVIES && it != Tab.SERIES) }.forEach { t ->
                RailItem(t.icon(), t.label, selected = state.tab == t) { state.tab = t }
            }
            Spacer(Modifier.weight(1f))
            RailItem(Icons.Filled.Search, "Buscar", selected = state.tab == Tab.SEARCH) { state.tab = Tab.SEARCH }
            RailItem(Icons.Filled.Settings, "Ajustes", selected = state.tab == Tab.SETTINGS) { state.tab = Tab.SETTINGS }
            state.updateAvailable?.let { up ->
                Text(
                    "Nueva versión ${up.version} — descargar",
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp).background(Brand.Red, Brand.Small)
                        .clickable { Updates.openInBrowser(up.url) }.padding(10.dp),
                )
            }
        }
        // ---- Barra superior + contenido ----
        Column(Modifier.weight(1f).fillMaxHeight()) {
            TopBar(state)
            state.status?.let { msg ->
                Text(msg, color = Brand.Text, modifier = Modifier.fillMaxWidth().background(Brand.Card).padding(horizontal = 20.dp, vertical = 8.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state.tab) {
                    Tab.HOME -> HomeScreen(state)
                    Tab.LIVE -> LiveScreen(state)
                    Tab.GUIDE -> if (Licencia.completa) GuideScreen(state) else LicenciaPage()
                    Tab.MY_VIEW -> MyViewScreen(state)
                    Tab.MOVIES -> MoviesScreen(state)
                    Tab.SERIES -> SeriesScreen(state)
                    Tab.LIBRARY -> LibraryScreen(state)
                    Tab.SEARCH -> SearchScreen(state)
                    Tab.SETTINGS -> SettingsHub(state)
                }
            }
        }
    }
}

/** Barra de arriba: título y un menú con el perfil y las acciones de vez en cuando. */
@Composable
private fun TopBar(state: AppState) {
    val profile = Config.profiles.firstOrNull { it.id == state.profileId }
    Row(
        Modifier.fillMaxWidth().background(Brand.Surface).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(state.tab.icon(), null, tint = Brand.Red, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Text(state.tab.label, color = Brand.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (state.loadingLive || state.loadingVod) Text("Actualizando…", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(end = 12.dp))
        var open by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "Más", tint = Brand.Text) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Brand.CardHi)) {
                MenuEntry("Perfil: " + (profile?.name ?: "Principal"), Icons.Filled.Person) { open = false; state.showProfilePicker = true }
                MenuEntry("Actualizar lista", Icons.Filled.Refresh) { open = false; state.refreshAll() }
                MenuEntry("Mi historial", Icons.Filled.History) { open = false; state.tab = Tab.MY_VIEW }
                MenuEntry("Licencia", Icons.Filled.VerifiedUser) { open = false; state.tab = Tab.SETTINGS; state.abrirLicencia = true }
                val exp = state.accounts.values.filterNotNull().map { it.expiresMillis }.filter { it > 0 }.minOrNull()
                if (exp != null) Text(
                    "Tu lista vence el " + SimpleDateFormat("dd/MM/yyyy").format(Date(exp)),
                    color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MenuEntry(label: String, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label, color = Brand.Text) },
    leadingIcon = { Icon(icon, null, tint = Brand.Red) },
    onClick = onClick,
)

@Composable
fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .background(if (selected) Brand.Red else Color.Transparent, Brand.Small)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = if (selected) Color.White else Brand.Muted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) Color.White else Brand.Text, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

// ---------------- Inicio (como HomeDashboard de la app) ----------------

@Composable
private fun HomeScreen(state: AppState) {
    val xtream = state.anyXtream
    LaunchedVod(state, xtream)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BigTile("TV en vivo", Icons.Filled.LiveTv, red = true, modifier = Modifier.weight(1.4f)) { state.tab = Tab.LIVE }
            if (xtream) {
                BigTile("Películas", Icons.Filled.Movie, modifier = Modifier.weight(1f)) { state.tab = Tab.MOVIES }
                BigTile("Series", Icons.Filled.Tv, modifier = Modifier.weight(1f)) { state.tab = Tab.SERIES }
            }
        }
        if (state.history.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            Text("Seguir viendo", color = Brand.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.history.take(15), key = { it.optString("key") }) { h -> HistoryCard(state, h, Modifier.width(220.dp)) }
            }
        }
        val favs = state.channels.filter { it.id in state.favorites }
        if (favs.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            Text("Canales favoritos", color = Brand.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(favs, key = { it.id }) { ch ->
                    Column(Modifier.width(150.dp).background(Brand.Card, Brand.Shape).clickable { state.playChannel(ch, favs) }.padding(12.dp)) {
                        RemoteImage(ch.logo, ch.display, Modifier.fillMaxWidth().height(70.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(ch.display, color = Brand.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchedVod(state: AppState, xtream: Boolean) {
    androidx.compose.runtime.LaunchedEffect(xtream) { if (xtream) state.ensureVod() }
}

/** Tarjeta de "Seguir viendo" / "Mi vista": canal, película o serie. */
@Composable
fun HistoryCard(state: AppState, h: org.json.JSONObject, modifier: Modifier = Modifier) {
    val type = h.optString("type")
    val id = h.optString("id")
    Row(
        modifier.background(Brand.Card, Brand.Shape).clickable {
            when (type) {
                "channel" -> state.channels.firstOrNull { it.id == id }?.let { ch -> state.playChannel(ch, state.channels.filter { it.categoryId == ch.categoryId }) }
                "movie" -> state.movies.firstOrNull { it.id == id }?.let(state::playMovie)
                "series" -> state.tab = Tab.SERIES
            }
        }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteImage(h.optString("logo").ifBlank { null }, h.optString("title"),
            Modifier.size(width = if (type == "channel") 64.dp else 44.dp, height = if (type == "channel") 42.dp else 64.dp).clip(Brand.Small),
            contentScale = if (type == "channel") ContentScale.Fit else ContentScale.Crop)
        Column(Modifier.padding(start = 10.dp)) {
            Text(h.optString("title"), color = Brand.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(when (type) { "channel" -> "Canal en vivo"; "movie" -> "Película"; else -> "Serie" }, color = Brand.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BigTile(title: String, icon: ImageVector, red: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (red) Brush.verticalGradient(listOf(Brand.Red, Brand.RedDark)) else Brush.verticalGradient(listOf(Brand.CardHi, Brand.Card))
    Column(
        modifier.height(150.dp).background(bg, Brand.Shape).clickable(onClick = onClick).padding(22.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, title, tint = Color.White, modifier = Modifier.size(44.dp))
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}
