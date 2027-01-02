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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities

/** Teclas del reproductor (vienen de la ventana o de la superficie de video). */
enum class PlayerKey { UP, DOWN, LEFT, RIGHT, SPACE, ESC, FULLSCREEN, MUTE, LIST }

/** El manejador activo de teclas del reproductor; Main.kt le pasa las teclas de la ventana. */
object PlayerKeys {
    @Volatile var handler: ((PlayerKey) -> Unit)? = null
    @Volatile var escribiendo = false
}

@Composable
fun PlayerScreen(state: AppState, req: PlayRequest) {
    if (!Vlc.ensure()) {
        MissingVlc(onBack = { state.playing = null })
        return
    }
    val component = remember { EmbeddedMediaPlayerComponent() }
    val player = remember { component.mediaPlayer() }

    var current by remember { mutableStateOf(req) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    var timeMs by remember { mutableLongStateOf(0L) }
    var lengthMs by remember { mutableLongStateOf(0L) }
    var volume by remember { mutableIntStateOf(Config.volume) }
    var muted by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var listOpen by remember { mutableStateOf(false) }
    var retries by remember { mutableIntStateOf(0) }
    var seekDrag by remember { mutableFloatStateOf(-1f) }
    var pendingStart by remember { mutableStateOf<PlayRequest?>(null) }
    // Reintentos cuando se corta: [aviso] es lo que se le dice al usuario mientras tanto
    var aviso by remember { mutableStateOf<String?>(null) }
    var vuelta by remember { mutableIntStateOf(0) }
    var seVio by remember { mutableStateOf(false) }
    var sinAudio by remember { mutableIntStateOf(0) }
    var avances by remember { mutableIntStateOf(0) }
    var ultimoAvance by remember { mutableLongStateOf(0L) }

    fun start(r: PlayRequest) {
        current = r
        failure = null
        buffering = true
        aviso = null; vuelta++
        avances = 0; ultimoAvance = System.currentTimeMillis()
        timeMs = 0; lengthMs = 0
        val cache = Config.int("buffer", 1500).let { if (r.isLive) it else maxOf(it, 3000) }
        val opts = buildList {
            add(":network-caching=$cache"); add(":http-reconnect")
            if (Config.bool("swDecoder", false)) add(":avcodec-hw=none")
        }.toTypedArray()
        // VLC exige que la superficie del video ya esté en pantalla; si no, no se reproduce
        if (!component.videoSurfaceComponent().isDisplayable) { pendingStart = r; return }
        runCatching { player.media().play(r.url, *opts) }
            .onFailure { failure = "No se pudo reproducir: ${it.message}" }
        r.channelId?.let { Config.lastChannel = it }
    }

    /** Algo elegido por el usuario: los reintentos parten de cero. */
    fun abrir(r: PlayRequest) { retries = 0; sinAudio = 0; seVio = false; start(r) }

    /** Se cortó solo. Un canal que ya se estaba viendo se reintenta sin límite; uno que nunca abrió, unas pocas veces. */
    fun cortado() {
        if (aviso != null) return
        isPlaying = false
        if (retries >= limiteReintentos(current.isLive, seVio)) {
            failure = if (current.isLive) "No se pudo reproducir. El canal puede estar fuera del aire." else "Se cortó la reproducción. Pulsa reproducir para seguir."
            return
        }
        retries++
        aviso = if (seVio) "Se cortó la señal. Reconectando…" else "El canal no responde. Probando de nuevo…"
        vuelta++
    }
    LaunchedEffect(vuelta) {
        if (aviso == null) return@LaunchedEffect
        delay(esperaReintento(retries))
        start(current)
    }
    // Veinte segundos seguidos sin cortes: la conexión se recuperó
    LaunchedEffect(isPlaying, vuelta) { if (isPlaying) { delay(20_000); retries = 0 } }
    // A veces el proveedor deja de mandar sin cerrar, y VLC se queda esperando con la imagen pegada
    LaunchedEffect(current.url) {
        while (current.isLive) {
            delay(2_000)
            if (isPlaying && aviso == null && avances > 20 && System.currentTimeMillis() - ultimoAvance > 12_000) cortado()
        }
    }

    fun zap(up: Boolean) {
        val r = current
        if (!r.isLive || r.queue.size < 2) return
        val i = r.queue.indexOfFirst { it.id == r.channelId }.coerceAtLeast(0)
        val dir = if (Config.bool("invertKeys", false)) !up else up
        val next = r.queue[(i + if (dir) -1 else 1).mod(r.queue.size)]
        state.recordChannel(next)
        abrir(r.copy(title = next.display, url = next.url, channelId = next.id, logo = next.logo))
    }

    // Tamaño de la imagen: se vuelve a aplicar en cada canal, porque el recorte depende de su resolución
    var aspect by remember { mutableIntStateOf(Config.int("aspect", 0)) }
    LaunchedEffect(aspect, current.url, isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        delay(300)
        runCatching { applyAspect(player, aspect, component.videoSurfaceComponent()) }
    }

    fun togglePause() { if (failure != null) abrir(current) else if (aviso != null) start(current) else if (player.status().isPlaying) player.controls().setPause(true) else player.controls().play() }

    fun handle(k: PlayerKey) {
        interaction++
        when (k) {
            PlayerKey.UP -> if (current.isLive) zap(true) else { volume = (volume + 10).coerceAtMost(150); player.audio().setVolume(volume) }
            PlayerKey.DOWN -> if (current.isLive) zap(false) else { volume = (volume - 10).coerceAtLeast(0); player.audio().setVolume(volume) }
            PlayerKey.LEFT -> if (!current.isLive) player.controls().skipTime(-10_000)
            PlayerKey.RIGHT -> if (!current.isLive) player.controls().skipTime(10_000)
            PlayerKey.SPACE -> togglePause()
            PlayerKey.ESC -> when {
                listOpen -> listOpen = false
                state.fullscreen -> state.fullscreen = false
                else -> state.playing = null
            }
            PlayerKey.FULLSCREEN -> state.fullscreen = !state.fullscreen
            PlayerKey.MUTE -> { muted = !muted; player.audio().setMute(muted) }
            PlayerKey.LIST -> if (current.isLive) listOpen = !listOpen
        }
    }

    DisposableEffect(Unit) {
        player.input().enableMouseInputHandling(false)
        player.input().enableKeyInputHandling(false)
        val ui: (() -> Unit) -> Unit = { block -> SwingUtilities.invokeLater { block() } }
        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = ui {
                isPlaying = true; buffering = false; failure = null; seVio = true; ultimoAvance = System.currentTimeMillis()
                // Subtítulos apagados salvo que el usuario los active en Ajustes
                if (!Config.bool("subtitles", false)) runCatching { mediaPlayer.subpictures().setTrack(-1) }
            }
            override fun paused(mediaPlayer: MediaPlayer) = ui { isPlaying = false }
            override fun stopped(mediaPlayer: MediaPlayer) = ui { isPlaying = false }
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) = ui { buffering = newCache < 100f }
            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) = ui { timeMs = newTime; buffering = false; avances++; ultimoAvance = System.currentTimeMillis() }
            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) = ui { lengthMs = newLength }
            override fun finished(mediaPlayer: MediaPlayer) = ui {
                isPlaying = false
                when {
                    current.isLive -> cortado()
                    // Terminó mucho antes del final: fue un corte, y se sigue desde donde iba
                    seCorto(timeMs, lengthMs) -> { current.resumeId?.let { Config.saveResume(it, timeMs) }; cortado() }
                    else -> state.playing = null
                }
            }
            override fun error(mediaPlayer: MediaPlayer) = ui {
                if (!current.isLive && timeMs > 0) current.resumeId?.let { Config.saveResume(it, timeMs) }
                cortado()
            }
        })
        val surface = component.videoSurfaceComponent()
        surface.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) handle(PlayerKey.FULLSCREEN) else interaction++
            }
        })
        surface.addMouseMotionListener(object : MouseAdapter() {
            override fun mouseMoved(e: MouseEvent) { interaction++ }
        })
        surface.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                awtKey(e.keyCode)?.let(::handle)
            }
        })
        PlayerKeys.handler = { k -> handle(k) }
        player.audio().setVolume(volume)
        pendingStart = req
        onDispose {
            PlayerKeys.handler = null
            current.resumeId?.let { id ->
                // Si se salió en medio de un corte, el reproductor ya no sabe por dónde iba: se conserva lo último guardado
                val t = player.status().time().takeIf { it > 0 } ?: timeMs
                val len = player.status().length().takeIf { it > 0 } ?: lengthMs
                if (t > 0) Config.saveResume(id, if (len > 0 && t > len - 60_000) 0 else t)
            }
            Config.volume = volume
            runCatching { player.controls().stop() }
            runCatching { component.release() }
            state.fullscreen = false
        }
    }

    // Arranca en cuanto la superficie del video está en pantalla (la agrega SwingPanel)
    LaunchedEffect(pendingStart) {
        val r = pendingStart ?: return@LaunchedEffect
        val surface = component.videoSurfaceComponent()
        var waited = 0
        while (!surface.isDisplayable && waited < 200) { delay(50); waited++ }
        pendingStart = null
        if (surface.isDisplayable) start(r) else failure = "No se pudo preparar la ventana del video."
    }

    // Retomar películas/episodios donde quedaron
    LaunchedEffect(lengthMs > 0) {
        val id = current.resumeId ?: return@LaunchedEffect
        val pos = Config.resumePosition(id)
        if (lengthMs > 0 && pos in 5_000 until lengthMs - 30_000) player.controls().setTime(pos)
    }

    // En vivo: si hay imagen pero no hay pista de audio durante 5 s, se reabre (máx. 3 veces)
    LaunchedEffect(current.url, isPlaying) {
        if (!current.isLive || !isPlaying) return@LaunchedEffect
        delay(5_000)
        if (player.status().isPlaying && player.audio().trackCount() <= 0 && sinAudio < 3) { sinAudio++; start(current) }
    }

    // Controles: se ocultan a los 4 s sin mover el mouse (solo en pantalla completa)
    LaunchedEffect(interaction, state.fullscreen) {
        controlsVisible = true
        if (state.fullscreen) { delay(4_000); controlsVisible = false }
    }


    // La lista de canales se cierra sola a los 30 s sin usarla
    var listUse by remember { mutableIntStateOf(0) }
    LaunchedEffect(listOpen, interaction, listUse) {
        if (listOpen) { delay(30_000); listOpen = false }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxHeight().background(Color.Black)) {
                SwingPanel(background = Color.Black, factory = { component }, modifier = Modifier.fillMaxSize())
            }
            if (listOpen && current.isLive) Box(
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); listUse++ } }
                },
            ) {
                ChannelSidePanel(
                    state = state,
                    queue = current.queue,
                    currentId = current.channelId,
                    onPick = { ch -> state.recordChannel(ch); abrir(current.copy(title = ch.display, url = ch.url, channelId = ch.id, logo = ch.logo)) },
                    onClose = { listOpen = false },
                )
            }
        }
        if (controlsVisible || !state.fullscreen || aviso != null || failure != null) {
            ControlsBar(
                state = state,
                req = current,
                isPlaying = isPlaying,
                status = failure ?: aviso ?: if (buffering) "Cargando…" else null,
                timeMs = if (seekDrag >= 0) (seekDrag * lengthMs).toLong() else timeMs,
                lengthMs = lengthMs,
                volume = volume,
                muted = muted,
                player = player,
                aspect = aspect,
                onAspect = { aspect = it; Config.setInt("aspect", it) },
                onBack = { state.playing = null },
                onToggle = ::togglePause,
                onZap = ::zap,
                onSeekDrag = { seekDrag = it; interaction++ },
                onSeekEnd = { if (seekDrag >= 0 && lengthMs > 0) player.controls().setTime((seekDrag * lengthMs).toLong()); seekDrag = -1f },
                onVolume = { volume = it; player.audio().setVolume(it); if (muted) { muted = false; player.audio().setMute(false) } },
                onMute = { handle(PlayerKey.MUTE) },
                onList = { handle(PlayerKey.LIST) },
                onFullscreen = { handle(PlayerKey.FULLSCREEN) },
                onQuality = { url -> abrir(current.copy(url = url)) },
            )
        }
    }
}

/** Cuánto esperar antes del intento número [intento]: cada vez más, para no ahogar a un proveedor caído. */
internal fun esperaReintento(intento: Int): Long = listOf(1_000L, 2_000L, 4_000L, 8_000L).getOrElse(intento - 1) { 15_000L }

internal fun limiteReintentos(enVivo: Boolean, seVio: Boolean): Int = if (!enVivo || !seVio) 4 else Int.MAX_VALUE

/** Una película que "termina" con más de minuto y medio por delante en realidad se cortó. */
internal fun seCorto(tiempo: Long, largo: Long): Boolean = largo > 0 && tiempo in 1 until largo - 90_000

private fun applyAspect(player: MediaPlayer, mode: Int, surface: java.awt.Component) {
    val video = player.video()
    video.setAspectRatio(when (mode) {
        1 -> "16:9"; 2 -> "4:3"; 3 -> "21:9"
        4 -> "${surface.width.coerceAtLeast(1)}:${surface.height.coerceAtLeast(1)}"
        else -> null
    })
    val size = video.videoDimension()
    video.setCropGeometry(if (mode in 101..200 && size != null) {
        val w = size.width * 100 / mode; val h = size.height * 100 / mode
        "${w}x$h+${(size.width - w) / 2}+${(size.height - h) / 2}"
    } else null)
}

fun awtKey(code: Int): PlayerKey? = when (code) {
    KeyEvent.VK_UP, KeyEvent.VK_PAGE_UP -> PlayerKey.UP
    KeyEvent.VK_DOWN, KeyEvent.VK_PAGE_DOWN -> PlayerKey.DOWN
    KeyEvent.VK_LEFT -> PlayerKey.LEFT
    KeyEvent.VK_RIGHT -> PlayerKey.RIGHT
    KeyEvent.VK_SPACE -> PlayerKey.SPACE
    KeyEvent.VK_ESCAPE, KeyEvent.VK_BACK_SPACE -> PlayerKey.ESC
    KeyEvent.VK_F, KeyEvent.VK_F11 -> PlayerKey.FULLSCREEN
    KeyEvent.VK_M -> PlayerKey.MUTE
    KeyEvent.VK_L, KeyEvent.VK_ENTER -> PlayerKey.LIST
    else -> null
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

@Composable
private fun ControlsBar(
    state: AppState,
    req: PlayRequest,
    isPlaying: Boolean,
    status: String?,
    timeMs: Long,
    lengthMs: Long,
    volume: Int,
    muted: Boolean,
    player: MediaPlayer,
    aspect: Int,
    onAspect: (Int) -> Unit,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onZap: (Boolean) -> Unit,
    onSeekDrag: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    onVolume: (Int) -> Unit,
    onMute: () -> Unit,
    onList: () -> Unit,
    onFullscreen: () -> Unit,
    onQuality: (String) -> Unit,
) {
    val chNow = req.queue.firstOrNull { it.id == req.channelId }
    val tNow = ahora()
    val programs = chNow?.let { state.programsFor(it) }.orEmpty()
    val now = programs.firstOrNull { it.start <= tNow && it.end > tNow }
    Column(Modifier.fillMaxWidth().background(Brand.Surface)) {
        // En vivo: avance del programa. Películas: barra para adelantar.
        if (req.isLive) Avance(now?.avance(tNow) ?: 0f, Modifier.fillMaxWidth(), 3.dp, Color(0x1FFFFFFF))
        else if (lengthMs > 0) Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp).height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(fmt(timeMs), color = Brand.Text, fontSize = 13.sp)
            Deslizador(timeMs.toFloat() / lengthMs, onSeekDrag, Modifier.weight(1f).padding(horizontal = 14.dp), Brand.Red, onSeekEnd)
            Text(fmt(lengthMs), color = Brand.Muted, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Qué se está viendo
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondo(Icons.AutoMirrored.Filled.ArrowBack, "Volver", fondo = Brand.CardHi, onClick = onBack)
                Spacer(Modifier.width(14.dp))
                if (chNow != null) { ChannelLogo(chNow, Modifier.size(width = 64.dp, height = 44.dp)); Spacer(Modifier.width(14.dp)) }
                Column {
                    Text(req.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = status ?: now?.let { "${it.title}, hasta las ${hhmm(it.end)}" } ?: if (req.isLive) "En vivo" else null
                    if (sub != null) Text(sub, color = Brand.Muted, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Transporte
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (req.isLive) BotonRedondo(Icons.Filled.KeyboardArrowUp, "Canal anterior", fondo = Brand.CardHi) { onZap(true) }
                else BotonRedondo(Icons.Filled.Replay10, "Retroceder 10 segundos", fondo = Brand.CardHi) { player.controls().skipTime(-10_000) }
                BotonRedondo(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (isPlaying) "Pausa" else "Reproducir", fondo = Brand.Red, lado = 54.dp, onClick = onToggle)
                if (req.isLive) BotonRedondo(Icons.Filled.KeyboardArrowDown, "Canal siguiente", fondo = Brand.CardHi) { onZap(false) }
                else BotonRedondo(Icons.Filled.Forward10, "Avanzar 10 segundos", fondo = Brand.CardHi) { player.controls().skipTime(10_000) }
            }
            // Herramientas
            Row(Modifier.weight(1.25f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                if (req.isLive && req.queue.isNotEmpty()) CtlButton(Icons.AutoMirrored.Filled.List, "Canales", onClick = onList)
                req.channelId?.let { id ->
                    val fav = id in state.favorites
                    CtlButton(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorito", activo = fav) { state.toggleFavorite(id) }
                }
                if (chNow != null && chNow.variants.size > 1) {
                    TrackMenu(Icons.Filled.HighQuality, "Calidad",
                        items = { chNow.variants.mapIndexed { i, v -> i to Names.qualityLabel(v.name) + " · " + v.name } },
                        selected = { chNow.variants.indexOfFirst { it.url == req.url } },
                        onSelect = { i -> chNow.variants.getOrNull(i)?.let { v -> onQuality(v.url) } })
                }
                TrackMenu(Icons.Filled.Audiotrack, "Audio",
                    items = { runCatching { player.audio().trackDescriptions().map { it.id() to it.description() } }.getOrDefault(emptyList()) },
                    selected = { runCatching { player.audio().track() }.getOrDefault(-1) },
                    onSelect = { runCatching { player.audio().setTrack(it) } })
                TrackMenu(Icons.Filled.Subtitles, "Subtítulos",
                    items = { runCatching { player.subpictures().trackDescriptions().map { it.id() to it.description() } }.getOrDefault(emptyList()) },
                    selected = { runCatching { player.subpictures().track() }.getOrDefault(-1) },
                    onSelect = { runCatching { player.subpictures().setTrack(it) } })
                TrackMenu(Icons.Filled.AspectRatio, "Aspecto",
                    items = { listOf(0 to "Original", 4 to "Estirar a la pantalla", 105 to "Zoom 105 %", 110 to "Zoom 110 %", 115 to "Zoom 115 %",
                        125 to "Zoom 125 %", 133 to "Zoom 133 % (cine)", 1 to "Forzar 16:9", 2 to "Forzar 4:3", 3 to "Forzar 21:9") },
                    selected = { aspect },
                    onSelect = onAspect)
                var copied by remember { mutableStateOf(false) }
                CtlButton(Icons.Filled.Link, if (copied) "¡Copiado!" else "Copiar link") {
                    runCatching {
                        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(req.url), null)
                        copied = true
                    }
                }
                LaunchedEffect(copied) { if (copied) { delay(2_000); copied = false } }
                IconButton(onClick = onMute) {
                    Icon(if (muted || volume == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, "Silenciar", tint = Brand.Text)
                }
                Deslizador(volume / 150f, { onVolume((it * 150).toInt()) }, Modifier.width(92.dp))
                Spacer(Modifier.width(14.dp))
                BotonRedondo(if (state.fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Pantalla completa", fondo = Brand.CardHi, onClick = onFullscreen)
            }
        }
    }
}

@Composable
private fun CtlButton(icon: ImageVector, label: String, activo: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.width(66.dp).tocable(Brand.Small, borde = false, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (activo) Brand.Red else Color.White, modifier = Modifier.size(22.dp))
        Text(label, color = Brand.Muted, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
    }
}

@Composable
private fun TrackMenu(
    icon: ImageVector,
    label: String,
    items: () -> List<Pair<Int, String>>,
    selected: () -> Int,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var sel by remember { mutableIntStateOf(-1) }
    Box {
        CtlButton(icon, label) { list = items(); sel = selected(); open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(Brand.CardHi)) {
            if (list.isEmpty()) DropdownMenuItem(text = { Text("No hay opciones") }, onClick = { open = false })
            list.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name.ifBlank { "Pista $id" }, color = if (id == sel) Color(0xFFFF5A52) else Brand.Text, fontWeight = if (id == sel) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { onSelect(id); open = false },
                )
            }
        }
    }
}

@Composable
private fun ChannelSidePanel(
    state: AppState,
    queue: List<Channel>,
    currentId: String?,
    onPick: (Channel) -> Unit,
    onClose: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        val i = queue.indexOfFirst { it.id == currentId }
        if (i > 2) listState.scrollToItem(i - 2)
    }
    var q by remember { mutableStateOf("") }
    val lista = if (q.isBlank()) queue else queue.filter { it.display.contains(q, true) }
    Column(Modifier.width(372.dp).fillMaxHeight().background(Brand.Surface).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchBox(q, { q = it }, "Buscar canal", Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            BotonRedondo(Icons.Filled.Close, "Cerrar", fondo = Brand.CardHi, lado = 36.dp, onClick = onClose)
        }
        LazyColumn(state = listState) {
            itemsIndexed(lista, key = { _, c -> c.id }) { _, ch ->
                val tn = ahora()
                val now = state.programsFor(ch).firstOrNull { it.start <= tn && it.end > tn }
                val on = ch.id == currentId
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp).height(62.dp).tocable(Brand.Small, if (on) Brand.CardHi else Color.Transparent, borde = false) { onPick(ch) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(4.dp).height(30.dp).background(if (on) Brand.Red else Color.Transparent, Pildora))
                    Spacer(Modifier.width(8.dp))
                    ChannelLogo(ch, Modifier.size(width = 58.dp, height = 40.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(ch.display, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (now != null) {
                            Text(now.title, color = Brand.Muted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Avance(now.avance(tn), Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingVlc(onBack: () -> Unit) {
    DisposableEffect(Unit) { PlayerKeys.handler = { if (it == PlayerKey.ESC) onBack() }; onDispose { PlayerKeys.handler = null } }
    Column(Modifier.fillMaxSize().background(Brand.Black).padding(48.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Falta el motor de video", color = Brand.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Esta copia de MM IPTV no trae VLC. Instala VLC de 64 bits desde videolan.org y vuelve a intentar.", color = Brand.Muted)
        Spacer(Modifier.height(20.dp))
        Row {
            Text("Descargar VLC", color = Brand.Red, modifier = Modifier.clickable { Updates.openInBrowser("https://www.videolan.org/vlc/") }.padding(10.dp))
            Text("Volver", color = Brand.Text, modifier = Modifier.clickable(onClick = onBack).padding(10.dp))
        }
    }
}
