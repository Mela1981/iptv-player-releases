/*
 * MM IPTV. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.ui.player

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import app.opentv.core.BufferPreset
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Channel
import app.opentv.data.model.SourceKind
import app.opentv.data.model.shownName
import app.opentv.player.PlaybackQueue
import app.opentv.player.PlayerController
import app.opentv.ui.LandscapeOnPhones
import app.opentv.core.findActivity
import app.opentv.ui.settings.ChannelPicker
import kotlinx.coroutines.delay

private const val EMPTY = 0L
private const val MAX_TILES = 4

/**
 * Dos o cuatro canales a la vez. Suena el que tiene el foco; OK (o un segundo toque) abre sus opciones.
 *
 * Cada recuadro es una conexión con el proveedor: si el plan no alcanza, se avisa en vez de dejar que
 * los canales se corten sin explicación.
 */
@Composable
fun MultiviewScreen(channelId: Long, onOpenFull: (Long) -> Unit, onBack: () -> Unit) {
    LandscapeOnPhones()
    KeepAwakeFullScreen()
    val graph = ServiceLocator.get(LocalContext.current)
    var saved by rememberSaveable { mutableStateOf(longArrayOf(channelId, EMPTY, EMPTY, EMPTY)) }
    var tiles by rememberSaveable { mutableIntStateOf(2) }
    var sound by rememberSaveable { mutableIntStateOf(0) }
    // Dónde está el control: en un recuadro vacío no cambia lo que suena
    var at by rememberSaveable { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var choosingFor by remember { mutableStateOf<Int?>(null) }
    var retries by remember { mutableStateOf(List(MAX_TILES) { 0 }) }
    val focus = remember { List(MAX_TILES) { FocusRequester() } }

    fun put(index: Int, id: Long) { saved = saved.copyOf().also { it[index] = id } }
    fun layout(count: Int) {
        // Al achicar se conservan los canales abiertos, no los recuadros
        if (count < tiles) {
            val open = saved.filter { it != EMPTY }.take(count)
            saved = LongArray(MAX_TILES) { open.getOrElse(it) { EMPTY } }
            sound = 0
            at = 0
        }
        tiles = count
    }

    val open = saved.take(tiles).count { it != EMPTY }
    val allowed by produceState<Int?>(null, channelId) {
        value = runCatching {
            val source = graph.catalogRepository.channel(channelId)?.let { graph.sourceRepository.byId(it.sourceId) }
            if (source?.kind == SourceKind.XTREAM) graph.xtreamApi.authenticate(source).maxConnections else null
        }.getOrNull()?.takeIf { it > 0 }
    }
    var hint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(9_000); hint = false }

    val busy = menuFor != null || choosingFor != null
    LaunchedEffect(busy, tiles) { if (!busy) { delay(60); runCatching { focus[at.coerceAtMost(tiles - 1)].requestFocus() } } }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
            for (row in 0 until tiles / 2) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (index in row * 2..row * 2 + 1) Box(
                    Modifier.weight(1f).fillMaxSize()
                        .focusRequester(focus[index])
                        .onFocusChanged { if (it.isFocused && !busy) { at = index; if (saved[index] != EMPTY) sound = index } }
                        .clickable(interactionSource = null, indication = null, enabled = !busy) {
                            when {
                                saved[index] == EMPTY -> { at = index; choosingFor = index }
                                sound != index -> { at = index; sound = index }
                                else -> menuFor = index
                            }
                        }
                        .border(3.dp, if (at == index) MaterialTheme.colorScheme.primary else Color.Transparent),
                ) {
                    val id = saved[index]
                    if (id == EMPTY) EmptyTile() else key(id, retries[index]) { Tile(id, hasSound = sound == index) }
                }
            }
        }

        val limit = allowed
        val note = when {
            limit != null && open > limit ->
                "Tu plan permite $limit ${if (limit == 1) "canal" else "canales"} a la vez. Los demás pueden cortarse."
            hint -> "Muévete para elegir cuál suena. OK para más opciones."
            else -> null
        }
        if (note != null && !busy) Text(
            note, color = Color.White, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 18.dp, vertical = 8.dp),
        )

        menuFor?.let { index ->
            Options(
                buildList {
                    add("Ver en pantalla completa" to { onOpenFull(saved[index]) })
                    add("Cambiar canal" to { menuFor = null; choosingFor = index })
                    add("Volver a cargar" to { retries = retries.mapIndexed { i, n -> if (i == index) n + 1 else n }; menuFor = null })
                    if (open > 1) add("Quitar" to {
                        put(index, EMPTY)
                        sound = (0 until tiles).first { it != index && saved[it] != EMPTY }
                        menuFor = null
                    })
                    add((if (tiles == 2) "Ver 4 canales" else "Ver 2 canales") to { layout(if (tiles == 2) 4 else 2); menuFor = null })
                },
                onClose = { menuFor = null },
            )
        }
        choosingFor?.let { index ->
            Chooser(onPick = { put(index, it); at = index; sound = index; choosingFor = null }, onClose = { choosingFor = null })
        }
    }
}

@Composable
private fun EmptyTile() = Column(
    Modifier.fillMaxSize().background(Color(0xFF111114)),
    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
) {
    Icon(Icons.Filled.Add, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(40.dp))
    Text("Agregar canal", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Tile(id: Long, hasSound: Boolean) {
    val context = LocalContext.current
    val graph = ServiceLocator.get(context)
    val scope = rememberCoroutineScope()
    val controller = remember {
        PlayerController(
            context.applicationContext, scope, graph.httpClient,
            subtitlesEnabled = false, bufferPreset = BufferPreset.SMALL, tile = true,
        )
    }
    val channel by produceState<Channel?>(null) { value = graph.catalogRepository.channel(id) }
    val state by controller.state.collectAsState()
    SideEffect { controller.player.volume = if (hasSound) 1f else 0f }

    // Al salir de la app se sueltan las conexiones; al volver, se retoman
    val owner = LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) visible = true
            if (event == Lifecycle.Event.ON_STOP) { visible = false; controller.stop() }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); controller.release() }
    }
    LaunchedEffect(channel, visible) {
        val c = channel ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        val source = graph.sourceRepository.byId(c.sourceId)
        controller.play(
            PlayerController.Request(
                url = graph.catalogRepository.resolvePlaybackUrl(c, source), title = c.shownName,
                userAgent = source?.userAgent ?: "OpenTV/0.1 (Android)",
                channelId = c.id, sourceId = c.sourceId, groupKey = c.groupKey,
            ),
            debounce = false,
        )
    }

    Box(Modifier.fillMaxSize()) {
        VideoFrame(controller.player, VideoAspect.FIT, contentKey = id)
        val now = state
        when {
            now is PlayerController.State.Error && !now.retrying -> Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                Text(
                    now.message, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(24.dp),
                )
            }
            now !is PlayerController.State.Playing -> CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        Row(
            Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasSound) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, "Con sonido", tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(channel?.shownName.orEmpty(), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun OptionRow(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = if (focused) MaterialTheme.colorScheme.onPrimary else Color.White,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

@Composable
private fun Options(options: List<Pair<String, () -> Unit>>, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { delay(40); runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose, indication = null, interactionSource = null), Alignment.Center) {
        Column(Modifier.widthIn(max = 360.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF17171B)).padding(10.dp)) {
            options.forEachIndexed { i, (text, action) -> OptionRow(text, if (i == 0) Modifier.focusRequester(first) else Modifier, action) }
        }
    }
}

/** La lista que se estaba mirando, y el buscador para cualquier otro canal. */
@Composable
private fun Chooser(onPick: (Long) -> Unit, onClose: () -> Unit) {
    var searching by remember { mutableStateOf(PlaybackQueue.items.isEmpty()) }
    if (searching) {
        Surface(Modifier.fillMaxSize()) { ChannelPicker(emptyList(), onPick = { onPick(it.id) }, onBack = onClose) }
        return
    }
    BackHandler(onBack = onClose)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose, indication = null, interactionSource = null), Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).heightIn(max = 440.dp).padding(vertical = 16.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF17171B)).padding(10.dp)) {
            OptionRow("Buscar otro canal…", Modifier.focusRequester(first)) { searching = true }
            LazyColumn(state = rememberLazyListState()) {
                itemsIndexed(PlaybackQueue.items) { _, item ->
                    OptionRow(listOfNotNull(item.number?.toString(), item.name).joinToString("   ")) { onPick(item.id) }
                }
            }
        }
    }
}

/**
 * Pantallas de video abiertas. Al pasar de una a otra, la nueva entra antes de que la anterior se
 * desarme; sin contarlas, la que se va devolvía las barras y el apagado de pantalla a la que llega.
 */
internal object VideoWindow { var holders = 0 }

@Composable
private fun KeepAwakeFullScreen() {
    val view = LocalView.current
    val window = LocalContext.current.findActivity()?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        VideoWindow.holders++
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            if (--VideoWindow.holders == 0) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                bars?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
