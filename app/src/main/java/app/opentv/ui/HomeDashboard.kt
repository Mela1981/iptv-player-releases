/*
 * MM IPTV — pantalla de Inicio: último canal, estrenos y accesos.
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Channel
import app.opentv.data.model.Movie
import app.opentv.data.model.Series
import app.opentv.data.model.shownName
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private val Red = Color(0xFFE10600)
// Cada acceso del menú con su color de icono
internal val AccentHistory = Color(0xFFF59E0B)
internal val AccentRefresh = Color(0xFF22C55E)
internal val AccentCache = Color(0xFFF97316)
internal val AccentSettings = Color(0xFFB4B8C2)

/** Cuántos estrenos se muestran por fila. */
private const val RELEASES_SHOWN = 20

/** Un acceso del menú del Inicio. */
internal data class HomeEntry(
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit,
)

/**
 * Inicio de MM IPTV: reúne el último canal y los estrenos y los muestra en [HomeShowcase], con el
 * mismo diseño en celular y TV.
 */
@Composable
fun HomeDashboard(
    tabs: List<Tab>,
    onSelectTab: (Tab) -> Unit,
    onOpenSearch: () -> Unit,
    onSearchText: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onClearCache: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onOpenMovie: (Movie) -> Unit,
    onOpenSeries: (Series) -> Unit,
    onOpenProfiles: () -> Unit,
    hasSources: Boolean,
    vodViewModel: VodViewModel = viewModel(),
) {
    val context = LocalContext.current
    val graph = remember { ServiceLocator.get(context) }
    val settings = remember { AppSettings.get(context) }

    val refreshList = rememberRefreshList()
    val conLicencia by app.opentv.licencia.Licencia.completa.collectAsState()
    val liveNow = rememberLiveNow(enabled = Tab.LIVE in tabs && conLicencia)

    // Último canal en vivo visto (lo guarda el reproductor al sintonizar)
    var lastChannel by remember { mutableStateOf(HomeSnapshot.lastChannel?.takeIf { it.id == settings.lastChannelId }) }
    LaunchedEffect(Unit) {
        val id = settings.lastChannelId
        if (id != 0L && Tab.LIVE in tabs) lastChannel = runCatching { graph.catalogRepository.channel(id) }.getOrNull().also { HomeSnapshot.lastChannel = it }
    }

    // Las películas y series se bajan al abrir su pestaña; si aún no están, el Inicio las pide en
    // segundo plano (con una pausa, para no competir con el arranque de la TV en vivo) y así
    // aparecen los estrenos y el fondo con carátulas.
    LaunchedEffect(hasSources) {
        if (hasSources && (Tab.MOVIES in tabs || Tab.SHOWS in tabs)) {
            delay(6_000)
            vodViewModel.ensureVodLoaded()
        }
    }

    // Estrenos: de lo último que agregó el proveedor, primero los de año más reciente
    val moviesFlow = remember { graph.catalogRepository.recentlyAddedMovies(200) }
    val seriesFlow = remember { graph.catalogRepository.recentlyAddedSeries(200) }
    val recentMovies by moviesFlow.collectAsState(initial = HomeSnapshot.movies)
    val recentSeries by seriesFlow.collectAsState(initial = HomeSnapshot.series)
    // Las categorías para adultos nunca aparecen en el Inicio
    val vodCategories by produceState(HomeSnapshot.categories, recentMovies.size, recentSeries.size) {
        value = runCatching { loadVodHomeCategories(graph) }.getOrDefault(VodHomeCategories())
        HomeSnapshot.categories = value
    }
    SideEffect { HomeSnapshot.movies = recentMovies; HomeSnapshot.series = recentSeries }
    // El año con que se ordena cada título queda fijo mientras la pantalla está abierta: al
    // completarse la ficha (año, imagen) los estrenos no saltan de lugar.
    val years = remember { HashMap<String, Int>() }
    val movieReleases = remember(recentMovies, vodCategories) {
        if (!vodCategories.ready) emptyList() else recentMovies
            .filterNot { (it.sourceId to it.categoryId) in vodCategories.adultMovies }
            .sortedByDescending { m -> years.getOrPut("m${m.id}") { m.year ?: 0 } }
            .take(RELEASES_SHOWN)
    }
    val seriesReleases = remember(recentSeries, vodCategories) {
        if (!vodCategories.ready) emptyList() else recentSeries
            .filterNot { (it.sourceId to it.categoryId) in vodCategories.adultSeries }
            .sortedByDescending { m -> years.getOrPut("s${m.id}") { m.year ?: 0 } }
            .take(RELEASES_SHOWN)
    }

    HomeShowcase(
        tabs = tabs,
        movies = movieReleases,
        series = seriesReleases,
        categories = vodCategories,
        lastChannel = lastChannel,
        liveNow = liveNow,
        shortcuts = buildList {
            if (Tab.MY_VIEW in tabs) add(HomeEntry(stringResource(R.string.nav_my_view), Icons.Filled.History, AccentHistory, { onSelectTab(Tab.MY_VIEW) }))
            add(HomeEntry(stringResource(R.string.home_profiles), Icons.Filled.Person, AccentSettings, onOpenProfiles))
            add(HomeEntry(stringResource(R.string.refresh_list), Icons.Filled.Refresh, AccentRefresh, refreshList))
            add(HomeEntry(stringResource(R.string.clear_cache), Icons.Filled.DeleteSweep, AccentCache, onClearCache))
            add(HomeEntry(stringResource(R.string.nav_settings), Icons.Filled.Settings, AccentSettings, onOpenSettings))
        },
        vodViewModel = vodViewModel,
        onSelectTab = onSelectTab,
        onOpenSearch = onOpenSearch,
        onSearchText = onSearchText,
        onOpenSettings = onOpenSettings,
        onPlayChannel = onPlayChannel,
        onOpenMovie = onOpenMovie,
        onOpenSeries = onOpenSeries,
    )
}

/**
 * Lo último que mostró el Inicio. La pantalla se desarma al abrir un canal o una ficha; sin esto, al
 * volver partía vacía, parpadeaba mientras leía todo de nuevo y perdía el lugar donde estaba el usuario.
 */
internal object HomeSnapshot {
    var movies: List<Movie> = emptyList()
    var series: List<Series> = emptyList()
    var categories = VodHomeCategories()
    var lastChannel: Channel? = null
    var liveNow: List<LiveNowItem> = emptyList()
    /** Lo oculto y bloqueado cuando se armó [liveNow]: si cambió, no se reutiliza. */
    var liveNowRules: Any? = null
}

/** Entrada suave al abrir el Inicio: cada tarjeta aparece un poco después de la anterior. */
@Composable
private fun rememberEntrance(index: Int): Float {
    var shown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(450, delayMillis = 70 * index, easing = FastOutSlowInEasing),
        label = "entrance",
    )
    return progress
}

/** Tarjeta "Seguir viendo": logo y nombre del último canal en vivo, con un punto rojo que late. */
@Composable
internal fun LastChannelCard(channel: Channel, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "lastScale")
    val entrance = rememberEntrance(3)
    val live = rememberInfiniteTransition(label = "liveDot")
    val dot by live.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dot",
    )
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = entrance
                translationY = (1f - entrance) * 40f
            }
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF2C2F38), Color(0xFF1B1D23))))
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x33E10600)), shape)
            .onFocusChanged { focused = it.isFocused }
            .remembersFocus("last")
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x33FFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            if (channel.logoUrl.isNullOrBlank()) {
                Icon(Icons.Filled.LiveTv, null, tint = Color.White, modifier = Modifier.size(36.dp))
            } else {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).graphicsLayer { alpha = dot }.clip(CircleShape).background(Red))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.home_last_channel),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xCCFFFFFF),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                channel.shownName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Red),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, stringResource(R.string.home_last_channel), tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}
