/*
 * MM IPTV — Inicio en celular y TV: portada con destacados, secciones en un desplegable y filas de pósters sin texto.
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Category
import app.opentv.data.model.Channel
import app.opentv.data.model.Movie
import app.opentv.data.model.Series
import app.opentv.data.model.StreamKind
import app.opentv.data.parser.displayTitle
import app.opentv.data.repo.GenreGroup
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

private val Brand = Color(0xFFE10600)
private val Page = Color(0xFF0A0B0E)
private val Muted = Color(0xFFA7ABB5)
private val Faint = Color(0xFF6B6F79)
private val MenuFill = Color(0xFF1C1F26)
private val CardFill = Color(0xFF1C1F26)

private const val HERO_ITEMS = 8
/** La portada, para [FocusMemory]. */
internal const val HERO_FOCUS = "hero"
/** Pósters por fila. */
private const val ROW_ITEMS = 20
private const val GENRE_ROWS = 6

internal val ADULT_NAME = Regex("""xxx|adult|porn|erotic|erótic|\+\s*18|18\s*\+""", RegexOption.IGNORE_CASE)
private val KIDS_NAME = Regex("""\bkids?\b|infantil|niñ[oa]s|\bninos\b|\bchildren\b|dibujos animados""", RegexOption.IGNORE_CASE)

/** Categorías de películas y series que el Inicio trata aparte. */
internal data class VodHomeCategories(
    val adultMovies: Set<Pair<Long, String?>> = emptySet(),
    val adultSeries: Set<Pair<Long, String?>> = emptySet(),
    val kidsMovies: List<Category> = emptyList(),
    val kidsSeries: List<Category> = emptyList(),
    val ready: Boolean = false,
)

internal suspend fun loadVodHomeCategories(graph: ServiceLocator.Graph): VodHomeCategories {
    val movies = graph.database.categories().allByKind(StreamKind.MOVIE)
    val series = graph.database.categories().allByKind(StreamKind.SERIES)
    fun adult(list: List<Category>) =
        list.filter { ADULT_NAME.containsMatchIn(it.name) }.map { it.sourceId to (it.id as String?) }.toSet()
    fun kids(list: List<Category>) =
        list.filter { KIDS_NAME.containsMatchIn(it.name) && !ADULT_NAME.containsMatchIn(it.name) }
    return VodHomeCategories(adult(movies), adult(series), kids(movies), kids(series), ready = true)
}

/** Una película o serie tal como la muestra la portada. */
private data class ShowItem(
    val key: String,
    val title: String,
    val poster: String?,
    val backdrop: String?,
    val year: Int?,
    val genre: String?,
    val rating: Double?,
    val movie: Movie? = null,
    val series: Series? = null,
)

private fun Movie.toShow() = ShowItem("m$id", displayTitle, posterUrl, backdropUrl, year, genre, rating, movie = this)
private fun Series.toShow() = ShowItem("s$id", displayTitle, posterUrl, backdropUrl, year, genre, rating, series = this)

/** Fichas ya completadas en esta sesión, para no volver a pedirlas al entrar y salir del Inicio. */
private val completed = mutableStateMapOf<String, ShowItem>()

private enum class Section(val labelRes: Int) {
    FEATURED(R.string.home_tab_featured),
    MOVIES(R.string.nav_movies),
    SERIES(R.string.nav_shows),
    KIDS(R.string.home_tab_kids),
}

@Composable
internal fun HomeShowcase(
    tabs: List<Tab>,
    movies: List<Movie>,
    series: List<Series>,
    categories: VodHomeCategories,
    lastChannel: Channel?,
    liveNow: List<LiveNowItem>,
    shortcuts: List<HomeEntry>,
    vodViewModel: VodViewModel,
    onSelectTab: (Tab) -> Unit,
    onOpenSearch: () -> Unit,
    onSearchText: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onOpenMovie: (Movie) -> Unit,
    onOpenSeries: (Series) -> Unit,
) {
    val graph = ServiceLocator.get(LocalContext.current)
    val wide = !isCompactWidth()
    val edge = if (wide) 24.dp else 16.dp
    val moviesOn = Tab.MOVIES in tabs
    val seriesOn = Tab.SHOWS in tabs
    val kidsMovieCats = if (moviesOn) categories.kidsMovies else emptyList()
    val kidsSeriesCats = if (seriesOn) categories.kidsSeries else emptyList()
    val sections = buildList {
        add(Section.FEATURED)
        if (moviesOn) add(Section.MOVIES)
        if (seriesOn) add(Section.SERIES)
        if (kidsMovieCats.isNotEmpty() || kidsSeriesCats.isNotEmpty()) add(Section.KIDS)
    }
    var chosen by rememberSaveable { mutableStateOf(Section.FEATURED) }
    val section = if (chosen in sections) chosen else Section.FEATURED
    BackHandler(enabled = section != Section.FEATURED) { chosen = Section.FEATURED }

    val movieShows = remember(movies, moviesOn) { if (moviesOn) movies.map { it.toShow() } else emptyList() }
    val seriesShows = remember(series, seriesOn) { if (seriesOn) series.map { it.toShow() } else emptyList() }

    // Kids se lee recién al abrir la sección
    val kidsOpen = section == Section.KIDS
    val kidsMovies by produceState(emptyList<ShowItem>(), kidsOpen, kidsMovieCats) {
        if (kidsOpen) value = kidsMovieCats.take(6)
            .flatMap { c -> graph.database.movies().observe(c.id, c.sourceId).first().take(20) }
            .distinctBy { it.id }.sortedByDescending { it.addedMillis }.take(30).map { it.toShow() }
    }
    val kidsSeries by produceState(emptyList<ShowItem>(), kidsOpen, kidsSeriesCats) {
        if (kidsOpen) value = kidsSeriesCats.take(6)
            .flatMap { c -> graph.database.series().observe(c.id, c.sourceId).first().take(20) }
            .distinctBy { it.id }.sortedByDescending { it.addedMillis }.take(30).map { it.toShow() }
    }

    val hero = when (section) {
        Section.FEATURED -> interleave(movieShows, seriesShows)
        Section.MOVIES -> movieShows
        Section.SERIES -> seriesShows
        Section.KIDS -> interleave(kidsMovies, kidsSeries)
    }.take(HERO_ITEMS)
    val movieRow = when (section) {
        Section.FEATURED, Section.MOVIES -> movieShows
        Section.KIDS -> kidsMovies
        Section.SERIES -> emptyList()
    }.take(ROW_ITEMS)
    val seriesRow = when (section) {
        Section.FEATURED, Section.SERIES -> seriesShows
        Section.KIDS -> kidsSeries
        Section.MOVIES -> emptyList()
    }.take(ROW_ITEMS)

    // La lista del proveedor suele traer solo el póster: la imagen ancha viene en la ficha. Se piden de a una,
    // solo para la portada y para lo que no trae póster.
    val visible = (hero + (movieRow + seriesRow).filter { it.poster.isNullOrBlank() }).distinctBy { it.key }
    CompleteShows(visible, vodViewModel)

    val genreMovies by vodViewModel.movieGenreRows.collectAsState()
    val genreSeries by vodViewModel.seriesGenreRows.collectAsState()
    val movieRows = remember(genreMovies, categories) {
        genreMovies.map { g -> GenreGroup(g.genre, g.items.filterNot { (it.sourceId to it.categoryId) in categories.adultMovies }) }
            .filter { it.items.isNotEmpty() && !ADULT_NAME.containsMatchIn(it.genre) }.take(GENRE_ROWS)
    }
    val seriesRows = remember(genreSeries, categories) {
        genreSeries.map { g -> GenreGroup(g.genre, g.items.filterNot { (it.sourceId to it.categoryId) in categories.adultSeries }) }
            .filter { it.items.isNotEmpty() && !ADULT_NAME.containsMatchIn(it.genre) }.take(GENRE_ROWS)
    }
    val loading by vodViewModel.vodLoading.collectAsState()

    val open: (ShowItem) -> Unit = { item ->
        item.movie?.let(onOpenMovie) ?: item.series?.let(onOpenSeries)
    }
    val movieTitle = stringResource(if (section == Section.MOVIES) R.string.home_movie_releases else R.string.nav_movies)
    val seriesTitle = stringResource(if (section == Section.SERIES) R.string.home_series_releases else R.string.nav_shows)

    val listen = rememberVoiceCommands(
        onPlayChannel = onPlayChannel,
        onSearch = onSearchText,
        onGo = { place ->
            when (place) {
                VoicePlace.LIVE -> if (Tab.LIVE in tabs) onSelectTab(Tab.LIVE)
                VoicePlace.MOVIES -> if (moviesOn) onSelectTab(Tab.MOVIES)
                VoicePlace.SERIES -> if (seriesOn) onSelectTab(Tab.SHOWS)
                VoicePlace.HISTORY -> if (Tab.MY_VIEW in tabs) onSelectTab(Tab.MY_VIEW)
                VoicePlace.SETTINGS -> onOpenSettings()
                VoicePlace.HOME -> chosen = Section.FEATURED
            }
        },
    )

    Column(Modifier.fillMaxSize().background(Page)) {
        if (wide) {
            // El menú lateral ya trae la marca y los accesos: aquí van la sección, la voz y la hora
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionMenu(sections, section) { chosen = it }
                Spacer(Modifier.weight(1f))
                VoiceButton(listen)
                Spacer(Modifier.width(20.dp))
                Clock()
            }
        } else {
            ShowcaseHeader(sections, section, { chosen = it }, listen, onOpenSearch, shortcuts)
        }
        // Cada sección parte desde arriba
        key(section) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                item(key = "hero") {
                    if (hero.isNotEmpty()) HeroPager(hero, wide, open)
                    else if (moviesOn || seriesOn) EmptyHero(loading || !categories.ready)
                }
                if (section == Section.FEATURED && liveNow.isNotEmpty()) {
                    item(key = "now") { LiveNowRow(liveNow, edge, onPlayChannel) { onSelectTab(Tab.LIVE) } }
                }
                if (section == Section.FEATURED && lastChannel != null) {
                    item(key = "last") {
                        Box(Modifier.padding(start = edge, end = edge, top = 16.dp)) {
                            LastChannelCard(lastChannel, onClick = { onPlayChannel(lastChannel) })
                        }
                    }
                }
                posterRow(
                    "movies", movieTitle, movieRow, wide, edge, open,
                    onMore = if (section == Section.KIDS) null else ({ onSelectTab(Tab.MOVIES) }),
                )
                posterRow(
                    "series", seriesTitle, seriesRow, wide, edge, open,
                    onMore = if (section == Section.KIDS) null else ({ onSelectTab(Tab.SHOWS) }),
                )
                if (section == Section.MOVIES) movieRows.forEach { g ->
                    posterRow("gm-${g.genre}", g.genre, g.items.map { it.toShow() }, wide, edge, open, onMore = null)
                }
                if (section == Section.SERIES) seriesRows.forEach { g ->
                    posterRow("gs-${g.genre}", g.genre, g.items.map { it.toShow() }, wide, edge, open, onMore = null)
                }
                item(key = "end") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

/** Pide la ficha completa (imagen ancha) de lo que se muestra, de a una. */
@Composable
private fun CompleteShows(visible: List<ShowItem>, vodViewModel: VodViewModel) {
    LaunchedEffect(visible.map { it.key }) {
        for (item in visible) {
            if (item.key in completed || item.backdrop != null) continue
            val full = try {
                item.movie?.let { vodViewModel.movieDetail(it.id)?.toShow() }
                    ?: item.series?.let { vodViewModel.seriesDetail(it.id)?.toShow() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            completed[item.key] = full ?: item
        }
    }
}

/** Borde blanco al enfocar con el control remoto; con el dedo no se nota. */
@Composable
internal fun Modifier.focusRing(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .border(3.dp, if (focused) Color.White else Color.Transparent, shape)
}

@Composable
private fun Clock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - now % 60_000L)
            now = System.currentTimeMillis()
        }
    }
    Text(
        remember(now) { SimpleDateFormat("HH:mm", Locale("es", "CL")).format(Date(now)) },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
    )
}

@Composable
private fun HeroDots(count: Int, current: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(count) { i ->
            val on = i == current
            Box(
                Modifier.width(if (on) 18.dp else 7.dp).height(7.dp).clip(CircleShape)
                    .background(if (on) Brand else Color(0x99FFFFFF)),
            )
        }
    }
}

/** Una película, una serie, una película… para que la portada muestre de las dos. */
private fun interleave(a: List<ShowItem>, b: List<ShowItem>): List<ShowItem> = buildList {
    for (i in 0 until maxOf(a.size, b.size)) {
        a.getOrNull(i)?.let(::add)
        b.getOrNull(i)?.let(::add)
    }
}

/** Celular: logo, sección, voz, buscar y un menú con todo lo demás. */
@Composable
private fun ShowcaseHeader(
    sections: List<Section>,
    current: Section,
    onSelect: (Section) -> Unit,
    onListen: () -> Unit,
    onOpenSearch: () -> Unit,
    entries: List<HomeEntry>,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarcaMm(30.dp)
        Spacer(Modifier.width(10.dp))
        SectionMenu(sections, current, onSelect)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onListen) {
            Icon(Icons.Filled.Mic, stringResource(R.string.voice_speak), tint = Brand)
        }
        IconButton(onClick = onOpenSearch) {
            Icon(Icons.Filled.Search, stringResource(R.string.nav_search), tint = Color.White)
        }
        var open by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { open = true }) {
                Icon(Icons.Filled.MoreVert, stringResource(R.string.home_more), tint = Color.White)
            }
            HomeMenu(open, { open = false }, entries)
        }
    }
}

/** Menú desplegable con icono y nombre. */
@Composable
internal fun HomeMenu(open: Boolean, onDismiss: () -> Unit, entries: List<HomeEntry>) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss, modifier = Modifier.background(MenuFill)) {
        entries.forEach { e ->
            DropdownMenuItem(
                text = { Text(e.label, color = Color.White) },
                leadingIcon = { Icon(e.icon, null, tint = e.accent) },
                onClick = { onDismiss(); e.onClick() },
            )
        }
    }
}

/** Recomendados, Películas, Series y Kids en un solo desplegable. */
@Composable
private fun SectionMenu(sections: List<Section>, current: Section, onSelect: (Section) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(CircleShape).background(MenuFill).focusRing(CircleShape)
                .clickable { open = true }
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(current.labelRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
            Icon(Icons.Filled.ArrowDropDown, null, tint = Muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(MenuFill)) {
            sections.forEach { s ->
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(s.labelRes),
                            color = if (s == current) Brand else Color.White,
                            fontWeight = if (s == current) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = { open = false; onSelect(s) },
                )
            }
        }
    }
}

/** La imagen pedida ([poster] o la ancha); si falta o no carga, la otra; y si tampoco, el nombre. */
@Composable
private fun ShowImage(item: ShowItem, modifier: Modifier, poster: Boolean = false) {
    val sources = remember(item.backdrop, item.poster, poster) {
        (if (poster) listOfNotNull(item.poster, item.backdrop) else listOfNotNull(item.backdrop, item.poster)).filter { it.isNotBlank() }.distinct()
    }
    var index by remember(sources) { mutableIntStateOf(0) }
    Box(modifier.background(CardFill), contentAlignment = Alignment.Center) {
        val url = sources.getOrNull(index)
        if (url == null) {
            // La portada ya escribe el nombre; un póster sin imagen lo necesita
            if (poster) Text(
                item.title, style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center,
                maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp),
            )
            else Icon(Icons.Filled.Movie, null, tint = Faint, modifier = Modifier.size(40.dp))
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // El póster es vertical: se recorta desde arriba, donde suelen estar las caras
                alignment = if (url == item.backdrop) Alignment.Center else Alignment.TopCenter,
                onError = { index++ },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Portada: no avanza sola. En celular se pasa con el dedo; en TV, con izquierda y derecha, y OK abre
 * la ficha. En el primer título, izquierda sale al menú lateral.
 */
@Composable
private fun HeroPager(items: List<ShowItem>, wide: Boolean, onOpen: (ShowItem) -> Unit) {
    val pager = rememberPagerState { items.size }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(20.dp)
    val frame = if (!wide) {
        Modifier.fillMaxWidth().aspectRatio(1.06f)
    } else {
        Modifier
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(310.dp)
            .clip(shape)
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> 0
                }
                val target = pager.targetPage + step
                if (step == 0 || target !in items.indices) {
                    false
                } else {
                    if (event.type == KeyEventType.KeyDown) scope.launch { pager.animateScrollToPage(target) }
                    true
                }
            }
    }
    Box(frame) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            items.getOrNull(page)?.let { base -> HeroPage(completed[base.key] ?: base, wide) }
        }
        HeroDots(items.size, pager.currentPage, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
        // Encima de todo: un solo punto de foco y toque para la portada completa
        Box(
            Modifier
                .fillMaxSize()
                .then(if (wide) Modifier.focusRing(shape) else Modifier)
                .remembersFocus(HERO_FOCUS)
                .clickable { items.getOrNull(pager.currentPage)?.let(onOpen) },
        )
    }
}

@Composable
private fun HeroPage(item: ShowItem, wide: Boolean) {
    Box(Modifier.fillMaxSize()) {
        ShowImage(item, Modifier.fillMaxSize())
        // En pantalla ancha un póster vertical recortado no se entiende: se muestra también entero
        if (wide && item.backdrop.isNullOrBlank() && !item.poster.isNullOrBlank()) {
            Box(Modifier.fillMaxSize().background(Color(0xB3000000)))
            AsyncImage(
                model = item.poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 40.dp, top = 24.dp, bottom = 24.dp)
                    .fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.35f to Color(0x33000000),
                    0.75f to Color(0xCC0A0B0E),
                    1f to Page,
                ),
            ),
        )
        // Solo el nombre: año, género y puntaje están en la ficha
        Text(
            item.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 34.dp),
        )
    }
}

@Composable
private fun EmptyHero(loading: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) CircularProgressIndicator(color = Brand)
        else Icon(Icons.Filled.Movie, null, tint = Faint, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(if (loading) R.string.home_loading_vod else R.string.home_empty_vod),
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
            textAlign = TextAlign.Center,
        )
    }
}

/** Una fila de pósters que se desliza de lado. El nombre aparece solo en el que está enfocado con el control. */
private fun LazyListScope.posterRow(
    id: String,
    title: String,
    shows: List<ShowItem>,
    wide: Boolean,
    edge: Dp,
    onOpen: (ShowItem) -> Unit,
    onMore: (() -> Unit)?,
) {
    if (shows.isEmpty()) return
    item(key = id) {
        Column {
            RowTitle(title, edge, onMore)
            LazyRow(
                contentPadding = PaddingValues(horizontal = edge, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(if (wide) 14.dp else 10.dp),
            ) {
                items(shows, key = { it.key }) { base -> PosterTile(completed[base.key] ?: base, if (wide) 128.dp else 112.dp, "$id:${base.key}") { onOpen(base) } }
            }
        }
    }
}

@Composable
private fun PosterTile(item: ShowItem, width: Dp, focusKey: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.width(width).aspectRatio(2f / 3f).clip(shape)
            .onFocusChanged { focused = it.isFocused }
            .remembersFocus(focusKey)
            .clickable(onClickLabel = item.title, onClick = onClick)
            .semantics { contentDescription = item.title },
    ) {
        ShowImage(item, Modifier.fillMaxSize(), poster = true)
        if (focused) Text(
            item.title,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).padding(8.dp),
        )
        if (focused) Box(Modifier.fillMaxSize().border(3.dp, Color.White, shape))
    }
}

/** Título de una fila. Si se puede ver más, el mismo título lleva a la sección completa. */
@Composable
internal fun RowTitle(title: String, edge: Dp, onMore: (() -> Unit)?) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.padding(start = edge - 8.dp, top = 12.dp)
            .then(if (onMore == null) Modifier else Modifier.clip(shape).focusRing(shape).clickable(onClick = onMore))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onMore != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted, modifier = Modifier.size(22.dp))
    }
}
