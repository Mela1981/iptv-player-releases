/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date

fun Tab.icon(): ImageVector = when (this) {
    Tab.HOME -> Icons.Filled.Home
    Tab.LIVE -> Icons.Filled.LiveTv
    Tab.MY_VIEW -> Icons.Filled.History
    Tab.MOVIES -> Icons.Filled.Movie
    Tab.SERIES -> Icons.Filled.Tv
    Tab.LIBRARY -> Icons.Filled.VideoLibrary
    Tab.SEARCH -> Icons.Filled.Search
    Tab.SETTINGS -> Icons.Filled.Settings
}

private val railTabs = listOf(Tab.HOME, Tab.LIVE, Tab.MOVIES, Tab.SERIES, Tab.LIBRARY, Tab.MY_VIEW)

/** Logo con la etiqueta PRO cuando hay una licencia pagada, como en Android. */
@Composable
fun MarcaMm(lado: Dp) {
    val pro = Licencia.completa && LicenciaRules.esPro(Licencia.guardada, System.currentTimeMillis())
    Box {
        MmLogo(lado, fondo = false)
        if (pro) Text(
            "PRO", color = Color.Black, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 3.dp)
                .background(Brand.Surface, RoundedCornerShape(6.dp)).padding(1.5.dp)
                .background(Color.White, RoundedCornerShape(5.dp)).padding(horizontal = 4.dp),
        )
    }
}

@Composable
fun MainScreen(state: AppState) {
    val xtream = state.anyXtream
    Column(Modifier.fillMaxSize().background(Brand.Black)) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            // ---- Menú lateral, el mismo de la app en TV ----
            BoxWithConstraints(Modifier.width(92.dp).fillMaxHeight().background(Brand.Surface)) {
            val bajo = maxHeight < 740.dp
            CompositionLocalProvider(MenuBajo provides bajo) {
            Column(Modifier.fillMaxSize().padding(vertical = if (bajo) 6.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MarcaMm(if (bajo) 46.dp else 58.dp)
                Spacer(Modifier.height(if (bajo) 6.dp else 16.dp))
                railTabs.filter { xtream || (it != Tab.MOVIES && it != Tab.SERIES) }.forEach { t ->
                    RailItem(t.icon(), if (t == Tab.MY_VIEW) "Historial" else t.label, state.tab == t) { state.ficha = null; state.tab = t }
                }
                Spacer(Modifier.weight(1f))
                RailItem(Icons.Filled.Search, "Buscar", state.tab == Tab.SEARCH) { state.ficha = null; state.tab = Tab.SEARCH }
                MasMenu(state)
                RailItem(Icons.Filled.Settings, "Ajustes", state.tab == Tab.SETTINGS) { state.ficha = null; state.tab = Tab.SETTINGS }
            }
            }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (state.tab) {
                    Tab.HOME -> HomeScreen(state)
                    Tab.LIVE -> LiveScreen(state)
                    Tab.MY_VIEW -> MyViewScreen(state)
                    Tab.MOVIES -> MoviesScreen(state)
                    Tab.SERIES -> SeriesScreen(state)
                    Tab.LIBRARY -> LibraryScreen(state)
                    Tab.SEARCH -> SearchScreen(state)
                    Tab.SETTINGS -> SettingsHub(state)
                }
                state.ficha?.let { FichaScreen(state, it) { state.ficha = null } }
            }
        }
        BarraEstado(state)
    }
}

/** Línea de abajo: dice qué se está cargando y si hay una versión nueva. Si no hay nada, no aparece. */
@Composable
private fun BarraEstado(state: AppState) {
    val cargando = state.loadingLive || state.loadingVod
    val texto = state.status ?: when {
        state.loadingLive -> "Actualizando canales…"
        state.loadingVod -> "Cargando películas y series…"
        else -> null
    }
    val nueva = state.updateAvailable
    if (texto == null && nueva == null) return
    Row(Modifier.fillMaxWidth().background(Brand.Card).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (texto != null) {
            if (cargando) { CircularProgressIndicator(Modifier.size(14.dp), Brand.Red, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)) }
            Text(texto, color = Brand.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))
        val avance = Updates.progreso
        if (nueva != null && avance != null) {
            CircularProgressIndicator({ avance }, Modifier.size(16.dp), color = Brand.Red, strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text(if (avance < 1f) "Bajando la versión ${nueva.version}: ${(avance * 100).toInt()} %" else "Instalando. La app se cierra y se abre sola.", color = Brand.Text, fontSize = 13.sp)
        } else if (nueva != null) {
            Text(Updates.falla ?: "Hay una versión nueva: ${nueva.version}", color = Brand.Text, fontSize = 13.sp)
            Spacer(Modifier.width(12.dp))
            Text(if (Updates.falla == null && Updates.puedeSola(nueva)) "Actualizar ahora" else "Descargar", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.tocable(Pildora, Brand.Red, Color(0xFFFF241D), borde = false) { state.actualizar(nueva) }.padding(horizontal = 14.dp, vertical = 5.dp))
        }
    }
}

/** Perfil, actualizar y lo que se usa de vez en cuando. */
@Composable
private fun MasMenu(state: AppState) {
    var open by remember { mutableStateOf(false) }
    val profile = Config.profiles.firstOrNull { it.id == state.profileId }
    Box {
        RailItem(Icons.Filled.MoreHoriz, "Más", false) { open = true }
        DropdownMenu(open, { open = false }, Modifier.background(Brand.CardHi)) {
            MenuEntry("Perfil: " + (profile?.name ?: "Principal"), Icons.Filled.Person) { open = false; state.showProfilePicker = true }
            MenuEntry("Actualizar lista", Icons.Filled.Refresh) { open = false; state.refreshAll() }
            MenuEntry("Licencia", Icons.Filled.VerifiedUser) { open = false; state.ficha = null; state.tab = Tab.SETTINGS; state.abrirLicencia = true }
            val exp = state.accounts.values.filterNotNull().map { it.expiresMillis }.filter { it > 0 }.minOrNull()
            if (exp != null) Text(
                "Tu lista vence el " + SimpleDateFormat("dd/MM/yyyy").format(Date(exp)),
                color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun MenuEntry(label: String, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label, color = Brand.Text) },
    leadingIcon = { Icon(icon, null, tint = Brand.Red) },
    onClick = onClick,
)

/** En ventanas de poca altura el menú se compacta para que quepa entero. */
private val MenuBajo = compositionLocalOf { false }

@Composable
fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.padding(vertical = if (MenuBajo.current) 0.dp else 2.dp).width(78.dp)
            .tocable(RoundedCornerShape(14.dp), if (selected) Brand.CardHi else Color.Transparent, if (selected) Brand.CardHi else Brand.Card, borde = false, onClick = onClick)
            .padding(vertical = if (MenuBajo.current) 6.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (selected) Brand.Red else Color(0xFFC4C7CF), modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (selected) Color.White else Brand.Muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}
