/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
@file:kotlin.OptIn(ExperimentalTextApi::class)

package app.opentv.ui.player

import androidx.compose.animation.core.tween
import androidx.compose.material3.LinearProgressIndicator
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.core.SleepTimer
import app.opentv.core.findActivity
import app.opentv.core.requestIgnoreBatteryOptimizations
import app.opentv.data.model.Channel
import app.opentv.data.model.Programme
import app.opentv.data.model.shownName
import app.opentv.diagnostics.StreamHealthRecorder
import app.opentv.diagnostics.StreamSuggestion
import app.opentv.player.PlaybackQueue
import app.opentv.player.PlayerController
import app.opentv.player.LivePlaybackSession
import app.opentv.ui.RecordingBackgroundDialog
import app.opentv.ui.RecordingBackgroundPrompt
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Full-screen live playback.
 *
 * The video fills the screen with no chrome. A single control bar slides up from the bottom and
 * holds everything — transport (play/pause, rewind, forward), and pickers for subtitles, audio,
 * quality and aspect ratio. It hides after a few seconds and any remote button brings it back.
 * Nothing is ever left permanently painted over the picture.
 *
 * Subtitles and audio come from the actual tracks in the stream ([PlayerController.tracks]) and
 * are selected explicitly — that is the fix for "captions on but nothing shows", which happens
 * when the renderer is merely enabled and left to guess a language.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    channelId: Long?,
    onBack: () -> Unit,
    onMultiview: (Long) -> Unit = {},
) {
    // Full-screen video on a phone is watched sideways; rotation is handed back on the way out.
    app.opentv.ui.LandscapeOnPhones()

    val context = LocalContext.current
    val view = LocalView.current
    val graph = remember { ServiceLocator.get(context) }
    val settings = remember { graph.settings }
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val subtitlesDefault by settings.subtitlesEnabled.collectAsState()
    val liveSession = remember { graph.livePlaybackSession }
    val controller = liveSession.controller
    val recorder = liveSession.recorder
    val liveStats by recorder.live.collectAsState()
    val statsOverlay by settings.statsOverlayEnabled.collectAsState()
    val autoSwitch by settings.autoSwitchOnBuffering.collectAsState()
    val state by controller.state.collectAsState()
    val tracks by controller.tracks.collectAsState()
    // What's recording right now, so the Record button can show as armed for this channel.
    val activeRecordings by graph.recordingRepository.observeActive().collectAsState(initial = emptyList())

    // Hold the screen awake while the player is on screen. A view-level keepScreenOn flag isn't
    // reliable on every TV box, so we set the window flag on the Activity directly — that's what
    // actually stops the system screensaver from firing mid-programme. keepScreenOn stays on too,
    // as a belt-and-braces backstop.
    DisposableEffect(Unit) {
        liveSession.attach(LivePlaybackSession.Surface.PLAYER)
        // The guide may have muted the shared player for a silent preview; full screen has sound.
        controller.player.volume = 1f
        val window = context.findActivity()?.window
        VideoWindow.holders++
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view.keepScreenOn = true
        // MM IPTV: pantalla completa de verdad en el celular — sin barra de estado ni de
        // navegación; aparecen un momento si el usuario desliza desde el borde.
        val insets = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        insets?.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose {
            if (--VideoWindow.holders == 0) {
                insets?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            view.keepScreenOn = false
            liveSession.detach(LivePlaybackSession.Surface.PLAYER)
            scope.cancel()
        }
    }

    var variants by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var currentId by remember { mutableStateOf<Long?>(null) }
    // The row of the browsing list that is playing. Differs from [currentId] once the viewer (or
    // the buffering rescue) has moved to another copy of the channel, which has its own id and no
    // row of its own — channel up/down must still step from the row they were on.
    var queueId by remember { mutableStateOf<Long?>(null) }
    // A better copy of the struggling channel, on offer until taken, dismissed or timed out.
    var suggestion by remember { mutableStateOf<StreamSuggestion?>(null) }
    // Set briefly after the app changed copy by itself, so the change is explained.
    var switchedTo by remember { mutableStateOf<String?>(null) }
    // The copy the app moved away from by itself, for as long as OK can still take the viewer back.
    var switchedFrom by remember { mutableStateOf<Channel?>(null) }
    // Each channel gets one offer per visit to the player: a suggestion that keeps coming back
    // after being ignored is nagging, and an automatic switch that can repeat is a loop.
    val offered = remember { HashSet<Long>() }
    // The channel we were on before this one — powers the "Last channel" recall in the list.
    var previousId by remember { mutableStateOf<Long?>(null) }
    // Digits typed on the remote accumulate here, then jump to that channel number after a beat.
    var numberEntry by remember { mutableStateOf("") }
    var paused by remember { mutableStateOf(false) }
    // MM IPTV: el tamaño de imagen se recuerda por canal
    val aspectKey = remember(variants, currentId) {
        variants.firstOrNull { it.id == currentId }?.let { it.groupKey.ifEmpty { it.name } }
    }
    var resizeMode by remember(aspectKey) {
        mutableIntStateOf(aspectKey?.let(settings::aspectFor) ?: settings.playerResizeMode.value)
    }

    // Parte oculta: al abrir un canal manda el cartel, y la barra alcanzaba a asomarse debajo
    var controlsVisible by remember { mutableStateOf(false) }

    // ---- Channel banner ----------------------------------------------------------------
    // The channel the banner is describing, and the guide data for it. [bannerChannelId] is set
    // synchronously on every switch so the banner is on screen before anything touches the
    // network; the programme fields fill in a moment later.
    var bannerChannelId by remember { mutableStateOf<Long?>(null) }
    var bannerItem by remember { mutableStateOf<PlaybackQueue.Item?>(null) }
    var bannerNow by remember { mutableStateOf<Programme?>(null) }
    var bannerNext by remember { mutableStateOf<Programme?>(null) }
    var bannerVisible by remember { mutableStateOf(false) }
    var infoExpanded by remember { mutableStateOf(false) }
    var bannerInteraction by remember { mutableIntStateOf(0) }
    // Drives the now/next progress bar. Ticked only while the banner is up.
    var clockMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var channelListVisible by remember { mutableStateOf(false) }
    // MM IPTV: selector de grupo dentro de la lista de canales del reproductor.
    var groupPickerVisible by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<List<app.opentv.data.model.Category>>(emptyList()) }
    var groupName by remember { mutableStateOf<String?>(null) }
    var interaction by remember { mutableIntStateOf(0) }
    // Offered once per session the first time the user records here while OpenTV isn't exempt from
    // battery optimisation, so the capture survives the screen sleeping. Never blocks recording.
    var showBackgroundPrompt by remember { mutableStateOf(false) }

    // Picture-in-picture. While the player is on it is "eligible" to shrink to a floating window
    // (pressing Home does it, handled in MainActivity); [inPip] drives hiding all the chrome.
    val inPip by app.opentv.core.PipState.inPip.collectAsState()
    val pipSupported = remember {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(
                android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE,
            )
    }
    DisposableEffect(Unit) {
        app.opentv.core.PipState.eligible = true
        onDispose {
            app.opentv.core.PipState.eligible = false
            app.opentv.core.PipState.isPlaying = false
        }
    }
    LaunchedEffect(paused) { app.opentv.core.PipState.isPlaying = !paused }
    val barFocus = remember { FocusRequester() }
    val panelFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() }

    val invertChannelKeys by settings.invertChannelKeys.collectAsState()

    // The channel list you were browsing, for channel up/down and the in-player list.
    // Reactive so it updates if loaded asynchronously or restored on boot.
    var queue by remember { mutableStateOf(PlaybackQueue.items) }

    fun reveal() {
        controlsVisible = true
        // One thing at the bottom of the screen at a time. The control bar already names the
        // channel, so a banner behind it would just be the same text twice.
        bannerVisible = false
        infoExpanded = false
        interaction++
    }

    /**
     * Flashes the channel banner for [id], optionally straight into its expanded form.
     *
     * Called with the *target* channel on a zap, before the tune is even requested — that is what
     * makes the banner instant and lets the user keep zapping without waiting for pictures.
     */
    fun showBanner(id: Long?, expand: Boolean = false) {
        if (id == null) return
        // Clear stale programme text when the channel actually changes, so the banner never shows
        // the previous channel's programme against the new channel's name.
        if (bannerChannelId != id) {
            bannerNow = null
            bannerNext = null
        }
        bannerChannelId = id
        bannerVisible = true
        if (expand) infoExpanded = true
        controlsVisible = false
        panel = Panel.NONE
        clockMillis = System.currentTimeMillis()
        bannerInteraction++
    }

    // MM IPTV: link del canal que se está viendo, para el botón "Copiar link".
    var lastUrl by remember { mutableStateOf<String?>(null) }

    // Cambio de canal en curso: la imagen anterior queda atenuada, con el logo del que viene encima,
    // hasta que llega su video. Viniendo de la guía con el mismo canal no hay nada que tapar.
    var tuning by remember { mutableStateOf(if (liveSession.openedFromGuide) Tuning.DONE else Tuning.ASKED) }
    LaunchedEffect(state, tuning) {
        when (val now = state) {
            is PlayerController.State.Buffering -> if (tuning == Tuning.ASKED) tuning = Tuning.LOADING
            is PlayerController.State.Playing -> if (tuning == Tuning.LOADING) tuning = Tuning.DONE
            // Mientras se va a reintentar solo, no se muestra como falla
            is PlayerController.State.Error -> if (tuning == Tuning.LOADING && !now.retrying) tuning = Tuning.DONE
            PlayerController.State.Ended -> if (tuning == Tuning.LOADING) tuning = Tuning.DONE
            else -> Unit
        }
    }

    fun tuneTo(channel: Channel, debounce: Boolean = false) {
        currentId = channel.id
        paused = false
        settings.lastChannelId = channel.id
        scope.launch {
            val source = graph.sourceRepository.byId(channel.sourceId)
            // Xtream/M3U carry a ready URL; a Stalker channel's URL is minted here from its cmd.
            val url = graph.catalogRepository.resolvePlaybackUrl(channel, source)
            lastUrl = url
            val reused = liveSession.play(
                PlayerController.Request(
                    url = url,
                    title = channel.shownName(settings.playlistMode.value == AppSettings.PlaylistMode.ORIGINAL),
                    userAgent = source?.userAgent ?: "OpenTV/0.1 (Android)",
                    isLive = true,
                    channelId = channel.id,
                    sourceId = channel.sourceId,
                    groupKey = channel.groupKey,
                ),
                debounce = debounce,
            )
            tuning = if (reused) Tuning.DONE else Tuning.ASKED
        }
    }

    var tuneJob by remember { mutableStateOf<Job?>(null) }

    fun playChannelId(id: Long, debounce: Boolean = false) {
        // Remember where we came from so "Last channel" can bounce straight back. Quality switches
        // go through tuneTo directly, so they never count as a channel change here.
        (queueId ?: currentId)?.let { if (it != id) previousId = it }
        queueId = id
        tuning = Tuning.ASKED
        tuneJob?.cancel()
        tuneJob = scope.launch {
            val channel = graph.catalogRepository.channel(id) ?: run { tuning = Tuning.DONE; return@launch }
            // The copy that has been measured to play best, when optimising has anything to say.
            val pick = graph.diagnostics.preferredCopy(channel)
            val list = graph.catalogRepository.variants(pick)
            variants = if (list.none { it.id == pick.id }) list + pick else list
            tuneTo(pick, debounce)
        }
    }

    /** Finds the 0-based index of the currently active channel in [queue], resolving variants and names. */
    fun findCurrentIndex(): Int {
        if (queue.isEmpty()) return -1
        val targetId = queueId ?: currentId ?: channelId
        // 1. Direct ID match
        val direct = queue.indexOfFirst { it.id == targetId }
        if (direct >= 0) return direct

        // 2. Match against any quality variant of the current channel
        val variantIds = variants.map { it.id }.toSet()
        val variantMatch = queue.indexOfFirst { it.id in variantIds }
        if (variantMatch >= 0) return variantMatch

        // 3. Fallback: match by channel number or name
        val currentChannel = variants.firstOrNull { it.id == targetId }
        if (currentChannel != null) {
            val byNumber = currentChannel.number?.let { num ->
                queue.indexOfFirst { it.number == num }
            } ?: -1
            if (byNumber >= 0) return byNumber

            val byName = queue.indexOfFirst {
                it.name.equals(currentChannel.name, ignoreCase = true) ||
                it.name.equals(currentChannel.displayName, ignoreCase = true)
            }
            if (byName >= 0) return byName
        }
        return -1
    }

    fun zapBy(delta: Int) {
        if (queue.isEmpty()) return
        val cur = findCurrentIndex()
        if (cur < 0) {
            // Channel not in current queue (e.g. queue was for another category or empty).
            // Fetch playlist channels from DB rather than arbitrarily jumping to 0.
            scope.launch {
                val targetId = queueId ?: currentId ?: channelId ?: return@launch
                val channel = graph.catalogRepository.channel(targetId) ?: return@launch
                val rawNames = (settings.playlistMode.value == AppSettings.PlaylistMode.ORIGINAL)
                val channels = withContext(Dispatchers.IO) {
                    graph.catalogRepository.observeChannels(channel.sourceId).firstOrNull()
                        ?: graph.catalogRepository.observeChannels(null).firstOrNull()
                        ?: emptyList()
                }
                if (channels.isNotEmpty()) {
                    val newItems = channels.map {
                        PlaybackQueue.Item(it.id, it.shownName(rawNames), it.logoUrl, it.number)
                    }
                    queue = newItems
                    PlaybackQueue.items = newItems
                    val newCur = newItems.indexOfFirst { it.id == channel.id }
                    if (newCur >= 0) {
                        val next = (newCur + delta).mod(newItems.size)
                        showBanner(newItems[next].id)
                        playChannelId(newItems[next].id, debounce = true)
                    }
                }
            }
            return
        }

        // Wraps round, like a TV: up from the first channel lands on the last.
        val next = (cur + delta).mod(queue.size)
        if (next == cur) return
        // Banner first and synchronously — it paints on this frame, from the in-memory queue.
        showBanner(queue[next].id)
        // Debounced tune: hold channel-up through ten channels and only the one you settle on is
        // actually opened. Without this, fast zapping starts (and abandons) a stream per channel,
        // which is what makes surfing feel like wading on a cheap box.
        playChannelId(queue[next].id, debounce = true)
    }

    /** Moves to another copy of the channel that is on, keeping the viewer's place in the list. */
    fun switchCopy(target: StreamSuggestion) {
        suggestion = null
        switchedFrom = null
        // Said out loud whether the viewer or the app chose it, so a changed picture is no mystery.
        switchedTo = listOf(target.channel.name, target.sourceName).filter { it.isNotBlank() }.joinToString(" · ")
        // The quality picker only lists one copy per quality; make sure the one now playing is in it.
        if (variants.none { it.id == target.channel.id }) variants = variants + target.channel
        tuneTo(target.channel)
    }

    /** Undoes a switch the app made by itself: back to the copy the viewer was on. */
    fun undoSwitch() {
        val back = switchedFrom ?: return
        switchedFrom = null
        switchedTo = null
        tuneTo(back)
    }

    fun zapChannel(up: Boolean) {
        // Standard TV remote convention: Channel Up (CH+ / Page Up) advances to next channel (+1),
        // Channel Down (CH- / Page Down) goes to previous channel (-1). Invertible in settings.
        val delta = if (up) {
            if (invertChannelKeys) -1 else 1
        } else {
            if (invertChannelKeys) 1 else -1
        }
        zapBy(delta)
    }

    fun zapDirection(up: Boolean) {
        // D-Pad navigation: Up is visual up in list (-1), Down is visual down (+1).
        val delta = if (up) -1 else 1
        zapBy(delta)
    }

    fun toggleRecord() {
        val active = activeRecordings.firstOrNull { it.channelId == currentId }
        if (active != null) {
            graph.recordingEngine.stop(active.id)
        } else {
            val channel = variants.firstOrNull { it.id == currentId } ?: return
            scope.launch { graph.recordingEngine.startChannel(channel) }
            if (RecordingBackgroundPrompt.shouldShow(context)) {
                RecordingBackgroundPrompt.markShown()
                showBackgroundPrompt = true
            }
        }
        interaction++
    }

    fun toggleFavourite() {
        val target = !(variants.firstOrNull { it.id == currentId }?.favourite ?: false)
        if (target && !app.opentv.licencia.Licencia.permite("Favoritos")) return
        scope.launch {
            // Same rule as the guide's star: favourite the whole logical channel, so the choice
            // survives switching quality variants from the player's Quality panel.
            val ids = variants.map { it.id }.ifEmpty { listOfNotNull(currentId) }
            ids.forEach { graph.catalogRepository.setChannelFavourite(it, target) }
            variants = variants.map { it.copy(favourite = target) }
        }
        interaction++
    }

    LaunchedEffect(channelId) {
        val id = channelId ?: return@LaunchedEffect
        val channel = graph.catalogRepository.channel(id) ?: return@LaunchedEffect
        val pick = graph.diagnostics.preferredCopy(channel)
        val list = graph.catalogRepository.variants(pick)
        variants = if (list.none { it.id == pick.id }) list + pick else list
        queueId = id
        showBanner(id)
        tuneTo(pick)

        // Ensure queue is populated (e.g. when booted straight to last channel or opened from search)
        if (queue.isEmpty() || findCurrentIndex() < 0) {
            val rawNames = (settings.playlistMode.value == AppSettings.PlaylistMode.ORIGINAL)
            val channels = withContext(Dispatchers.IO) {
                graph.catalogRepository.observeChannels(channel.sourceId).firstOrNull()
                    ?: graph.catalogRepository.observeChannels(null).firstOrNull()
                    ?: emptyList()
            }
            if (channels.isNotEmpty()) {
                val newItems = channels.map {
                    PlaybackQueue.Item(it.id, it.shownName(rawNames), it.logoUrl, it.number)
                }
                queue = newItems
                PlaybackQueue.items = newItems
            }
        }
    }

    // The buffering rescue. When the stream on screen keeps stalling, look for another copy of the
    // same channel with a better record on this device and offer it — or take it, if the viewer
    // has asked for that in settings.
    val struggling = liveStats?.let { it.struggling && it.channelId == currentId } == true
    LaunchedEffect(struggling, currentId) {
        val id = currentId ?: return@LaunchedEffect
        // Keyed on the place in the channel list, not the copy: after a switch the new copy must
        // not earn a fresh offer, or two bad copies would bounce the viewer back and forth.
        if (!struggling || paused || !offered.add(queueId ?: id)) return@LaunchedEffect
        val channel = graph.catalogRepository.channel(id) ?: return@LaunchedEffect
        val best = graph.diagnostics.bestAlternative(channel) ?: return@LaunchedEffect
        if (currentId != id) return@LaunchedEffect
        if (autoSwitch) {
            // The copy being moved to has had its one chance too, so two bad copies cannot
            // bounce the viewer back and forth.
            offered.add(best.channel.id)
            switchCopy(best)
            switchedFrom = channel
        } else {
            suggestion = best
            // Clear the bottom of the screen so OK means "switch" and nothing else.
            if (panel == Panel.NONE && !channelListVisible) controlsVisible = false
        }
    }
    LaunchedEffect(suggestion) {
        if (suggestion == null) return@LaunchedEffect
        delay(SUGGESTION_TIMEOUT_MILLIS)
        suggestion = null
    }
    LaunchedEffect(switchedTo) {
        if (switchedTo == null) return@LaunchedEffect
        delay(SWITCHED_NOTICE_MILLIS)
        switchedTo = null
        switchedFrom = null
    }
    // An offer belongs to the channel it was made for.
    LaunchedEffect(queueId, currentId) { suggestion = null }
    // Going back only makes sense while still on the channel the switch happened on.
    LaunchedEffect(queueId) { switchedFrom = null }
    // The guide suppresses captions in its small preview. Re-apply the full-screen preference even
    // when the same prepared media item is handed over and its tracks therefore do not change.
    LaunchedEffect(subtitlesDefault) {
        if (subtitlesDefault) controller.setSubtitlesEnabled(true) else controller.disableText()
    }

    // Sleep timer: when the armed deadline passes, stop and leave the player. Re-arming from
    // settings restarts this effect with the new deadline.
    val sleepDeadline by SleepTimer.deadline.collectAsState()
    LaunchedEffect(sleepDeadline) {
        val d = sleepDeadline ?: return@LaunchedEffect
        val wait = d - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        SleepTimer.clear()
        liveSession.stop()
        onBack()
    }

    // Apply the saved captions default once the stream's tracks arrive. Only auto-selects when
    // nothing is chosen yet, so it never overrides a track the user picked by hand.
    LaunchedEffect(tracks) {
        val hasText = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT }
        val textChosen = tracks.groups.any { g ->
            g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { g.isTrackSelected(it) }
        }
        if (subtitlesDefault && hasText && !textChosen) controller.setSubtitlesEnabled(true)
    }

    // Resolve the banner's channel row and its guide data. The queue is checked first because
    // it is already in memory, so the compact row needs no I/O at all; the database is only
    // consulted for a channel that isn't in the list being browsed.
    LaunchedEffect(bannerChannelId) {
        val id = bannerChannelId ?: return@LaunchedEffect
        val fromQueue = queue.firstOrNull { it.id == id }
        if (fromQueue != null) bannerItem = fromQueue
        val channel = graph.catalogRepository.channel(id) ?: return@LaunchedEffect
        if (fromQueue == null) {
            bannerItem = PlaybackQueue.Item(channel.id, channel.shownName, channel.logoUrl, channel.number)
        }
        // Every variant's candidates, in trust order — same resolution the guide grid uses, so
        // the player and the guide never disagree about what's on.
        val epgIds = graph.catalogRepository.variants(channel).flatMap { it.epgCandidates }.distinct()
        val (live, upNext) = graph.epgRepository.nowNext(epgIds, System.currentTimeMillis())
        bannerNow = live
        bannerNext = upNext
    }

    // Banner auto-hide. Expanded gets longer, because reading a synopsis takes longer than
    // reading a channel name.
    LaunchedEffect(bannerVisible, bannerInteraction, infoExpanded) {
        if (!bannerVisible) return@LaunchedEffect
        delay(if (infoExpanded) INFO_TIMEOUT_MILLIS else BANNER_TIMEOUT_MILLIS)
        bannerVisible = false
        infoExpanded = false
    }

    // Tick while the banner is up so the progress bar creeps forward instead of freezing at
    // whatever it was when the banner appeared.
    LaunchedEffect(bannerVisible) {
        while (bannerVisible) {
            delay(CLOCK_TICK_MILLIS)
            clockMillis = System.currentTimeMillis()
        }
    }

    // Auto-hide the bar after a few seconds — but never while paused or with a picker open.
    LaunchedEffect(controlsVisible, interaction, state, paused, panel) {
        if (controlsVisible && !paused && panel == Panel.NONE &&
            state is PlayerController.State.Playing
        ) {
            delay(CONTROLS_TIMEOUT_MILLIS)
            controlsVisible = false
        }
    }

    // MM IPTV: la lista de canales y los menús se cierran solos a los 30 s sin usar el control
    LaunchedEffect(channelListVisible, groupPickerVisible, panel, interaction) {
        if (channelListVisible || panel != Panel.NONE) {
            delay(MENU_TIMEOUT_MILLIS)
            channelListVisible = false
            groupPickerVisible = false
            panel = Panel.NONE
        }
    }

    // Focus: a picker's first row when one is open, otherwise the bar, otherwise the full-screen
    // catcher (so the next remote press brings the bar back).
    LaunchedEffect(controlsVisible, panel) {
        if (controlsVisible) {
            delay(40)
            runCatching { if (panel != Panel.NONE) panelFocus.requestFocus() else barFocus.requestFocus() }
        } else {
            runCatching { rootFocus.requestFocus() }
        }
    }

    // Back steps back out one layer at a time — channel list, then picker, then the control bar —
    // and only leaves the player once nothing is on screen. From immersive it's a single press out,
    // so it never traps you. Leaving hands the stream to the guide, which carries on showing it
    // rather than reloading it.
    val playerView = remember { arrayOfNulls<androidx.media3.ui.PlayerView>(1) }
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600
    var leaving by remember { mutableStateOf(false) }
    val leaveScope = androidx.compose.runtime.rememberCoroutineScope()
    fun handleBack() {
        // MM IPTV: Atrás solo cierra lo que el usuario abrió (lista, menú, info ampliada).
        // El cartel, la barra y la sugerencia se ocultan solos, así que no gastan una pulsación.
        when {
            channelListVisible -> channelListVisible = false
            panel != Panel.NONE -> panel = Panel.NONE
            infoExpanded -> infoExpanded = false
            leaving -> Unit
            else -> {
                leaving = true
                leaveScope.launch {
                    val toGuide = liveSession.openedFromGuide
                    VideoTransition.freeze(
                        playerView[0], controller.player,
                        if (toGuide && settings.guidePreviewVideo.value && !compact) VideoTransition.Kind.TO_GUIDE else VideoTransition.Kind.FADE,
                    )
                    // Solo la guía sigue con el canal; volviendo a otra parte, el sonido se corta con la imagen
                    if (toGuide) liveSession.prepareHandoff(LivePlaybackSession.Surface.GUIDE)
                    onBack()
                }
            }
        }
    }
    // A phone's back gesture; the remote's Back key is taken in the key handler below.
    BackHandler { handleBack() }

    // Number entry: once digits stop coming, jump to that channel number in the browsing list.
    LaunchedEffect(numberEntry) {
        if (numberEntry.isEmpty()) return@LaunchedEffect
        delay(NUMBER_ENTRY_TIMEOUT_MILLIS)
        val num = numberEntry.toIntOrNull()
        numberEntry = ""
        val target = num?.let { n -> queue.firstOrNull { it.number == n } }
        if (target != null) {
            showBanner(target.id)
            playChannelId(target.id)
        }
    }

    // Focus the channel list when it opens; hand focus back to the video catcher when it closes.
    LaunchedEffect(Unit) {
        runCatching { rootFocus.requestFocus() }
    }
    LaunchedEffect(channelListVisible) {
        if (channelListVisible) {
            delay(40)
            runCatching { listFocus.requestFocus() }
        } else if (!controlsVisible) {
            runCatching { rootFocus.requestFocus() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                // Consume both halves of the TV remote's Back key here. Navigating on key-up keeps
                // that same event from reaching MainScreen's exit handler during the transition.
                if (event.key == Key.Back || event.key == Key.Escape) {
                    if (event.type == KeyEventType.KeyUp) handleBack()
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val digit = keyToDigit(event.key)
                when {
                    // Typing a channel number jumps to it, TiviMate-style.
                    digit != null -> {
                        numberEntry = (numberEntry + digit).take(4)
                        reveal(); interaction++; true
                    }
                    // Info shows the banner, and a second press expands it to the full synopsis.
                    // Menu is accepted as an alias because plenty of remotes — Fire TV's included —
                    // have no Info key at all; those users also get the Info button on the bar.
                    event.key == Key.Info || event.key == Key.Menu -> {
                        if (bannerVisible) {
                            infoExpanded = !infoExpanded
                            bannerInteraction++
                        } else {
                            showBanner(currentId, expand = true)
                        }
                        true
                    }
                    // Dedicated remote channel keys (CH+, CH-, PageUp, PageDown) always change channels.
                    event.key == Key.ChannelUp || event.key == Key.PageUp -> { zapChannel(up = true); true }
                    event.key == Key.ChannelDown || event.key == Key.PageDown -> { zapChannel(up = false); true }
                    // A picker or the channel list owns the whole d-pad while it's up.
                    channelListVisible || panel != Panel.NONE -> {
                        interaction++
                        false
                    }
                    // D-pad channel up/down works whether or not the bar is showing.
                    event.key == Key.DirectionUp -> { zapDirection(up = true); true }
                    event.key == Key.DirectionDown -> { zapDirection(up = false); true }
                    // With the bar up, left/right drive its buttons; let them through.
                    controlsVisible -> {
                        interaction++
                        false
                    }
                    // A better copy is on offer and nothing else is on screen: OK takes it.
                    suggestion != null && isSelectKey(event.key) -> { suggestion?.let(::switchCopy); true }
                    // The app has just changed copy by itself: OK goes back to the old one.
                    switchedFrom != null && switchedTo != null && isSelectKey(event.key) -> { undoSwitch(); true }
                    // Immersive: left opens the channel list, right the quality picker.
                    event.key == Key.DirectionLeft -> { if (queue.isNotEmpty()) channelListVisible = true; true }
                    event.key == Key.DirectionRight -> {
                        if (variants.size > 1) { reveal(); panel = Panel.QUALITY }; true
                    }
                    else -> { reveal(); true }
                }
            }
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(Unit) {
                // Tocar o deslizar en cualquier parte también cuenta como estar usando el menú
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press ||
                            event.type == androidx.compose.ui.input.pointer.PointerEventType.Release
                        ) interaction++
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { if (controlsVisible) controlsVisible = false else reveal() }
            }
            // MM IPTV: en el celular, deslizar hacia arriba o abajo cambia de canal.
            .pointerInput(queue) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (queue.size > 1 && kotlin.math.abs(total) > 120.dp.toPx()) {
                            zapChannel(up = total < 0)
                        }
                    },
                ) { change, dragAmount ->
                    change.consume()
                    total += dragAmount
                }
            },
    ) {
        VideoFrame(controller.player, if (inPip) VideoAspect.FIT else resizeMode, contentKey = currentId, onView = { playerView[0] = it })

        MatchScreenToVideo(controller)
        ZapCover(visible = tuning != Tuning.DONE && !inPip, item = bannerItem?.takeIf { it.id == bannerChannelId })

        // The channel number as you type it, top-right, until it resolves.
        if (numberEntry.isNotEmpty() && !inPip) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(32.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 28.dp, vertical = 16.dp),
            ) {
                Text(numberEntry, color = Color.White, style = MaterialTheme.typography.displaySmall)
            }
        }

        // Stream health, top-left, for as long as the viewer has it switched on.
        val stats = liveStats
        if (statsOverlay && stats != null && !inPip && !channelListVisible) {
            StreamStatsOverlay(stats, Modifier.align(Alignment.TopStart).padding(24.dp))
        }

        // The buffering rescue: an offer while the screen is otherwise clear, or a note that the
        // switch was made.
        val offer = suggestion
        val switched = switchedTo
        if (!inPip && !channelListVisible) {
            when {
                switched != null ->
                    StreamSwitchedCard(
                        switched,
                        canUndo = switchedFrom != null,
                        onUndo = ::undoSwitch,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
                    )
                offer != null && !controlsVisible ->
                    StreamSuggestionCard(
                        offer,
                        onAccept = { switchCopy(offer) },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
                    )
            }
        }

        when (val current = state) {
            is PlayerController.State.Buffering -> if (tuning == Tuning.DONE) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text(current.title, color = Color.White)
                    }
                }
            }

            is PlayerController.State.Error -> if (tuning == Tuning.DONE) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(48.dp),
                    ) {
                        Text(current.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            current.message,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = { controller.retry() }) { Text(stringResource(R.string.common_try_again)) }
                    }
                }
            }

            else -> Unit
        }

        val channelTitle = when (val s = state) {
            is PlayerController.State.Buffering -> s.title
            is PlayerController.State.Playing -> s.title
            is PlayerController.State.Error -> s.title
            else -> ""
        }

        AnimatedVisibility(
            visible = controlsVisible && !inPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
                    // Keep the controls clear of the phone/tablet system nav bar (and the side nav
                    // bar / display cutout in landscape). Zero on a TV, so the 10-foot layout is
                    // unchanged; the gradient above stays full-bleed to the screen edge.
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .padding(horizontal = 28.dp, vertical = 20.dp),
            ) {
                // The open picker sits above the transport row.
                if (panel != Panel.NONE) {
                    OptionPanel(
                        panel = panel,
                        controller = controller,
                        settings = settings,
                        tracks = tracks,
                        variants = variants,
                        currentId = currentId,
                        resizeMode = resizeMode,
                        onResize = { mode ->
                            resizeMode = mode
                            aspectKey?.let { settings.setAspectFor(it, mode) } ?: settings.setPlayerResizeMode(mode)
                        },
                        onTune = { tuneTo(it) },
                        firstFocus = panelFocus,
                        onDone = { panel = Panel.NONE; interaction++ },
                    )
                    Spacer(Modifier.height(16.dp))
                }

                if (channelTitle.isNotEmpty()) {
                    Text(
                        channelTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // One row, never wrapped. Every chip is measured at its natural size, then the whole
                // row is scaled down by a single factor to fit the available width (see barScale).
                // No per-label font switching: all icons, text and gaps shrink together, and the
                // factor is computed from the longest label each chip can show so toggling a state
                // (e.g. Favourite -> Remove favourite) never resizes the bar.
                val labelStyle = MaterialTheme.typography.labelLarge
                val chips = buildList {
                    // MM IPTV: en pantalla táctil no hay control remoto — botones para la lista,
                    // el grupo y subir/bajar de canal.
                    if (queue.isNotEmpty()) {
                        add(ChipSpec(Icons.AutoMirrored.Filled.List, stringResource(R.string.player_channels), channelListVisible) {
                            channelListVisible = true; controlsVisible = false
                        })
                    }
                    if (queue.size > 1) {
                        add(ChipSpec(Icons.Filled.KeyboardArrowUp, stringResource(R.string.player_channel_up), false) {
                            zapChannel(up = true); interaction++
                        })
                        add(ChipSpec(Icons.Filled.KeyboardArrowDown, stringResource(R.string.player_channel_down), false) {
                            zapChannel(up = false); interaction++
                        })
                    }
                    if (controller.isSeekable) {
                        add(ChipSpec(Icons.Filled.FastRewind, stringResource(R.string.player_rewind), false) {
                            controller.seekBackward(); interaction++
                        })
                    }
                    add(
                        ChipSpec(
                            icon = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            label = if (paused) stringResource(R.string.common_play) else stringResource(R.string.player_pause),
                            selected = false,
                            focus = true,
                        ) {
                            paused = !paused
                            controller.player.playWhenReady = !paused
                            interaction++
                        },
                    )
                    if (controller.isSeekable) {
                        add(ChipSpec(Icons.Filled.FastForward, stringResource(R.string.player_forward), false) {
                            controller.seekForward(); interaction++
                        })
                    }

                    add(ChipSpec(Icons.Filled.Info, stringResource(R.string.player_info), false) {
                        showBanner(currentId, expand = true)
                    })
                    val favourite = variants.firstOrNull { it.id == currentId }?.favourite ?: false
                    add(
                        ChipSpec(
                            icon = if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            label = stringResource(
                                if (favourite) R.string.common_remove_favourite else R.string.common_favourite,
                            ),
                            // Measure against the longer of the two labels so the bar doesn't resize.
                            measureLabel = stringResource(R.string.common_remove_favourite),
                            selected = favourite,
                            tint = if (favourite) Color(0xFFFFC107) else null,
                        ) { toggleFavourite() },
                    )

                    // En la TV no hay dónde pegarlo, y cada botón de más achica a los otros
                    if (settings.appMode.value != AppSettings.AppMode.TV) add(ChipSpec(Icons.Filled.Link, "Copiar link", false) {
                        val link = lastUrl
                        if (link != null) {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("MM IPTV", link))
                            android.widget.Toast.makeText(context, "Link del canal copiado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        interaction++
                    })
                    add(ChipSpec(Icons.Filled.Subtitles, stringResource(R.string.player_subtitles), panel == Panel.SUBTITLES) {
                        panel = if (panel == Panel.SUBTITLES) Panel.NONE else Panel.SUBTITLES; interaction++
                    })
                    add(ChipSpec(Icons.Filled.Audiotrack, stringResource(R.string.player_audio), panel == Panel.AUDIO) {
                        panel = if (panel == Panel.AUDIO) Panel.NONE else Panel.AUDIO; interaction++
                    })
                    if (variants.size > 1) {
                        add(ChipSpec(Icons.Filled.HighQuality, stringResource(R.string.player_quality), panel == Panel.QUALITY) {
                            panel = if (panel == Panel.QUALITY) Panel.NONE else Panel.QUALITY; interaction++
                        })
                    }
                    add(ChipSpec(Icons.Filled.AspectRatio, stringResource(R.string.player_aspect), panel == Panel.ASPECT) {
                        panel = if (panel == Panel.ASPECT) Panel.NONE else Panel.ASPECT; interaction++
                    })
                    add(
                        ChipSpec(
                            icon = Icons.Filled.Speed,
                            label = stringResource(R.string.player_stats),
                            selected = statsOverlay,
                            tint = liveStats?.let { gradeColor(it.grade) },
                        ) { settings.setStatsOverlayEnabled(!statsOverlay); interaction++ },
                    )
                    val recordingThis = activeRecordings.any { it.channelId == currentId }
                    add(
                        ChipSpec(
                            icon = Icons.Filled.FiberManualRecord,
                            label = if (recordingThis) stringResource(R.string.common_stop) else stringResource(R.string.player_record),
                            measureLabel = stringResource(R.string.player_record),
                            selected = recordingThis,
                            tint = Color(0xFFE53935),
                        ) { toggleRecord() },
                    )
                    currentId?.let { id ->
                        add(ChipSpec(Icons.Filled.GridView, "Varios canales", false) { onMultiview(id) })
                    }
                    if (pipSupported) {
                        add(ChipSpec(Icons.Filled.PictureInPictureAlt, stringResource(R.string.player_pop_out), false) {
                            (context.findActivity() as? app.opentv.MainActivity)?.enterPipNow()
                            interaction++
                        })
                    }
                }

                BoxWithConstraints {
                    val scale = barScale(chips.map { it.measureLabel }, maxWidth, labelStyle)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(BAR_GAP_BETWEEN * scale),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        chips.forEach { spec ->
                            BarChip(
                                icon = spec.icon,
                                label = spec.label,
                                selected = spec.selected,
                                focusRequester = if (spec.focus) barFocus else null,
                                iconTint = spec.tint,
                                scale = scale,
                                onClick = spec.onClick,
                            )
                        }
                    }
                }
            }
        }

        // The channel banner. Mutually exclusive with the control bar: both live at the bottom,
        // and the bar already carries the channel name.
        val bannerRow = bannerItem
        AnimatedVisibility(
            visible = bannerVisible && !controlsVisible && !inPip && bannerRow != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (bannerRow != null) {
                InfoBanner(
                    item = bannerRow,
                    now = bannerNow,
                    next = bannerNext,
                    expanded = infoExpanded,
                    nowMillis = clockMillis,
                )
            }
        }

        // Left-side transparent channel list — d-pad Left opens it, pick a channel to switch.
        AnimatedVisibility(
            visible = channelListVisible && !inPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            val currentIndex = findCurrentIndex().coerceAtLeast(0)
            val listState = rememberLazyListState()
            LaunchedEffect(Unit) { runCatching { listState.scrollToItem(currentIndex) } }
            Column(
                Modifier
                    .fillMaxHeight()
                    .width(420.dp)
                    .background(Color(0xF20B0B0D))
                    .padding(vertical = 16.dp),
            ) {
                // MM IPTV: tocar el título abre los grupos; elegir uno carga sus canales aquí mismo.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            groupPickerVisible = !groupPickerVisible
                            if (groupPickerVisible && groups.isEmpty()) {
                                scope.launch {
                                    groups = runCatching { graph.catalogRepository.liveCategories() }
                                        .getOrDefault(emptyList())
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        groupName ?: stringResource(R.string.player_groups),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        if (groupPickerVisible) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.player_groups),
                        tint = Color.White,
                    )
                }
                if (groupPickerVisible) {
                    LazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(groups, key = { _, g -> "${g.sourceId}:${g.id}" }) { _, group ->
                            Text(
                                group.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val merged = settings.playlistMode.value != app.opentv.core.AppSettings.PlaylistMode.ORIGINAL
                                            val chans = graph.catalogRepository
                                                .observeChannels(group.sourceId, group.id).first()
                                                .filter { !it.hidden }
                                            val shown = if (merged) {
                                                val best = chans.groupBy { it.groupKey.ifEmpty { it.id.toString() } }
                                                    .mapValues { (_, v) -> v.maxByOrNull { it.qualityRank }!! }
                                                chans.filter { best[it.groupKey.ifEmpty { it.id.toString() }] == it }
                                            } else chans
                                            val items = shown.map {
                                                PlaybackQueue.Item(it.id, it.shownName(!merged), it.logoUrl, it.number)
                                            }
                                            if (items.isNotEmpty()) {
                                                queue = items
                                                PlaybackQueue.items = items
                                                groupName = group.name
                                            }
                                            groupPickerVisible = false
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                    return@Column
                }
                Spacer(Modifier.height(8.dp))
                // A quick "jump back to the channel you just left" pin, TiviMate-style.
                val lastItem = previousId?.let { pid -> queue.firstOrNull { it.id == pid } }
                if (lastItem != null && lastItem.id != (queueId ?: currentId)) {
                    ChannelListRow(
                        item = lastItem,
                        playing = false,
                        focusRequester = null,
                        trailingLabel = stringResource(R.string.player_last),
                        onClick = {
                            playChannelId(lastItem.id)
                            channelListVisible = false
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                }
                LazyColumn(state = listState) {
                    itemsIndexed(queue, key = { _, item -> item.id }) { index, item ->
                        ChannelListRow(
                            item = item,
                            playing = item.id == (queueId ?: currentId),
                            focusRequester = if (index == currentIndex) listFocus else null,
                            onClick = {
                                playChannelId(item.id)
                                channelListVisible = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showBackgroundPrompt) {
        RecordingBackgroundDialog(
            onAllow = {
                showBackgroundPrompt = false
                context.requestIgnoreBatteryOptimizations()
            },
            onDismiss = { showBackgroundPrompt = false },
        )
    }
}

@Composable
private fun ChannelListRow(
    item: PlaybackQueue.Item,
    playing: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    trailingLabel: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Color.White
        playing -> Color.White.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val fg = if (focused) Color.Black else Color.White
    val red = MaterialTheme.colorScheme.primary
    // MM IPTV: qué dan ahora en cada canal. Se busca solo si la fila se queda en pantalla.
    val context = LocalContext.current
    val now by androidx.compose.runtime.produceState<Programme?>(null, item.id) {
        delay(200)
        val graph = ServiceLocator.get(context)
        val channel = graph.catalogRepository.channel(item.id) ?: return@produceState
        val ids = graph.catalogRepository.variants(channel).flatMap { it.epgCandidates }.distinct()
        value = graph.epgRepository.nowNext(ids, System.currentTimeMillis()).first
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .background(bg)
            // El canal en pantalla lleva una barra roja; el blanco es solo para donde está el control
            .drawBehind { if (playing) drawRect(red, size = size.copy(width = 4.dp.toPx())) }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A "Last" tag, or the channel number if the provider gives one — a fixed-width slot so
        // the logos and names line up down the list.
        Text(
            item.number?.toString().orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = fg.copy(alpha = 0.7f),
            maxLines = 1,
            modifier = Modifier.width(48.dp),
        )
        AsyncImage(
            model = item.logoUrl,
            contentDescription = null,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            now?.let { programme ->
                Text(
                    programme.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingLabel != null) {
            Spacer(Modifier.width(8.dp))
            Text(trailingLabel, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.7f), maxLines = 1)
        }
    }
}

private enum class Panel { NONE, SUBTITLES, AUDIO, QUALITY, ASPECT }

@OptIn(UnstableApi::class)
@Composable
private fun OptionPanel(
    panel: Panel,
    controller: PlayerController,
    settings: app.opentv.core.AppSettings,
    tracks: Tracks,
    variants: List<Channel>,
    currentId: Long?,
    resizeMode: Int,
    onResize: (Int) -> Unit,
    onTune: (Channel) -> Unit,
    firstFocus: FocusRequester,
    onDone: () -> Unit,
) {
    val offLabel = stringResource(R.string.player_subtitles_off)
    val audioOffLabel = stringResource(R.string.player_audio_off)
    val standardLabel = stringResource(R.string.player_quality_standard)
    var forAll by remember { mutableStateOf(false) }
    val audioSync by settings.audioSyncMillis.collectAsState()
    val options: List<Option> = when (panel) {
        Panel.SUBTITLES -> buildSubtitleOptions(controller, settings, tracks, offLabel, onDone)
        // MM IPTV: el menú queda abierto para ir ajustando mientras se mira la boca de quien habla
        Panel.AUDIO -> buildAudioOptions(controller, tracks, audioOffLabel, onDone) + listOfNotNull(
            Option("La voz va antes: atrasarla 50 ms", false) { settings.setAudioSyncMillis(audioSync + 50) },
            Option("La voz va después: adelantarla 50 ms", false) { settings.setAudioSyncMillis(audioSync - 50) },
            if (audioSync == 0) null
            else Option("Quitar ajuste (${if (audioSync > 0) "+" else ""}$audioSync ms)", true) { settings.setAudioSyncMillis(0) },
        )
        Panel.QUALITY -> variants.map { v ->
            Option(v.qualityLabel.ifEmpty { standardLabel }, v.id == currentId) { onTune(v); onDone() }
        }
        // MM IPTV: queda abierto para ver el cambio al tiro y probar varios
        Panel.ASPECT -> VideoAspect.options.map { (mode, name) ->
            Option(name, resizeMode == mode) { forAll = false; onResize(mode) }
        } + Option("Usar este en todos los canales", forAll) { settings.setAspectForAll(resizeMode); forAll = true }
        Panel.NONE -> emptyList()
    }

    val title = when (panel) {
        Panel.SUBTITLES -> stringResource(R.string.player_subtitles)
        Panel.AUDIO -> stringResource(R.string.player_audio)
        Panel.QUALITY -> stringResource(R.string.player_quality)
        Panel.ASPECT -> stringResource(R.string.player_aspect_ratio_title)
        Panel.NONE -> ""
    }

    Column(
        Modifier
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.92f))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.7f))
        Spacer(Modifier.height(8.dp))
        Column(
            // En un celular acostado hay poco alto: sin este tope, el menú sacaba los botones de la pantalla
            Modifier
                .heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 235).coerceIn(110, 260).dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (options.isEmpty()) {
                Text(stringResource(R.string.player_none_available), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(8.dp))
            }
            options.forEachIndexed { index, option ->
                OptionRow(
                    label = option.label,
                    selected = option.selected,
                    onClick = option.onClick,
                    focusRequester = if (index == 0) firstFocus else null,
                )
            }
        }
    }
}

private data class Option(val label: String, val selected: Boolean, val onClick: () -> Unit)

@OptIn(UnstableApi::class)
private fun buildSubtitleOptions(
    controller: PlayerController,
    settings: app.opentv.core.AppSettings,
    tracks: Tracks,
    offLabel: String,
    onDone: () -> Unit,
): List<Option> {
    val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val anySelected = textGroups.any { g -> (0 until g.length).any { g.isTrackSelected(it) } }
    val list = mutableListOf<Option>()
    list += Option(offLabel, !anySelected) {
        controller.disableText()
        settings.setSubtitlesEnabled(false)
        onDone()
    }
    textGroups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            list += Option(trackLabel(format.label, format.language, list.size), group.isTrackSelected(i)) {
                controller.selectTrack(group, i)
                settings.setSubtitlesEnabled(true)
                onDone()
            }
        }
    }
    return list
}

@OptIn(UnstableApi::class)
private fun buildAudioOptions(
    controller: PlayerController,
    tracks: Tracks,
    offLabel: String,
    onDone: () -> Unit,
): List<Option> {
    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val anySelected = audioGroups.any { g -> (0 until g.length).any { g.isTrackSelected(it) } }
    val list = mutableListOf<Option>()
    list += Option(offLabel, !anySelected) {
        controller.disableAudio()
        onDone()
    }
    audioGroups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            list += Option(trackLabel(format.label, format.language, list.size), group.isTrackSelected(i)) {
                controller.selectTrack(group, i)
                onDone()
            }
        }
    }
    return list
}

private fun trackLabel(label: String?, language: String?, index: Int): String {
    if (!label.isNullOrBlank()) return label
    if (!language.isNullOrBlank() && language != "und") {
        return runCatching { Locale(language).displayLanguage.ifBlank { language } }.getOrDefault(language)
    }
    return "Pista ${index + 1}"
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester?,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f)
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else Color.White
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = fg, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.common_selected), tint = fg)
        }
    }
}

/** One control-bar button. [measureLabel] is the longest text this button may ever show. */
private data class ChipSpec(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean,
    val measureLabel: String = label,
    val tint: Color? = null,
    val focus: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Uniform scale for the whole control bar: text widths are measured at the base style, fixed
 * overhead (icon, padding, icon/text gap, gap between buttons) is added, and the resulting natural
 * width is compared with what's available. Every button then uses the same factor, so nothing is
 * clipped and no single label gets a special font size. Measuring the longest possible label keeps
 * the factor stable across state changes (favourite, record).
 */
@Composable
private fun barScale(labels: List<String>, maxWidth: Dp, style: TextStyle): Float {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, maxWidth, style, density) {
        val textPx = labels.sumOf { measurer.measure(it, style).size.width }.toFloat()
        val perChipPx = with(density) { (BAR_PAD_HORIZONTAL * 2f + BAR_ICON + BAR_ICON_GAP).toPx() }
        val gapsPx = with(density) { (BAR_GAP_BETWEEN * (labels.size - 1).coerceAtLeast(0).toFloat()).toPx() }
        val naturalPx = textPx + labels.size.toFloat() * perChipPx + gapsPx
        if (naturalPx <= 0f) 1f else (with(density) { maxWidth.toPx() } / naturalPx).coerceIn(0.5f, 1f)
    }
}

@Composable
private fun BarChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    iconTint: Color? = null,
    scale: Float = 1f,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val container = when {
        focused -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val content = if (focused) MaterialTheme.colorScheme.onPrimary else Color.White
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize * scale)

    Row(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .then(
                if (focused) Modifier.border(2.dp * scale, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = BAR_PAD_HORIZONTAL * scale, vertical = BAR_PAD_VERTICAL * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(BAR_ICON * scale), tint = if (focused) content else (iconTint ?: content))
        Spacer(Modifier.width(BAR_ICON_GAP * scale))
        Text(label, style = style, color = content, maxLines = 1, softWrap = false)
    }
}

private val BAR_ICON = 18.dp
private val BAR_PAD_HORIZONTAL = 14.dp
private val BAR_PAD_VERTICAL = 10.dp
private val BAR_ICON_GAP = 6.dp
private val BAR_GAP_BETWEEN = 10.dp

private const val CONTROLS_TIMEOUT_MILLIS = 5_000L
private const val MENU_TIMEOUT_MILLIS = 30_000L

/** How long a "better copy available" offer waits for an answer before leaving. */
private const val SUGGESTION_TIMEOUT_MILLIS = 15_000L
private const val SWITCHED_NOTICE_MILLIS = 10_000L

private fun isSelectKey(key: Key): Boolean =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/** How long the compact channel banner stays up after a zap. */
private const val BANNER_TIMEOUT_MILLIS = 5_000L

/** Longer, for the expanded synopsis — it's there to be read, not glanced at. */
private const val INFO_TIMEOUT_MILLIS = 15_000L

/** Progress-bar refresh while the banner is up. A minute's drift is invisible on a 4px bar. */
private const val CLOCK_TICK_MILLIS = 20_000L
private const val NUMBER_ENTRY_TIMEOUT_MILLIS = 2_000L

/** Maps a remote's number keys (top row and numeric keypad) to a digit, or null for other keys. */
private fun keyToDigit(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

private enum class Tuning { ASKED, LOADING, DONE }

/** Lo que se ve entre un canal y otro: la última imagen atenuada y el logo del canal que viene. */
@Composable
private fun ZapCover(visible: Boolean, item: PlaybackQueue.Item?) {
    AnimatedVisibility(visible, enter = fadeIn(tween(ZAP_IN_MILLIS)), exit = fadeOut(tween(ZAP_OUT_MILLIS))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                    if (item?.logoUrl != null) AsyncImage(item.logoUrl, contentDescription = null, modifier = Modifier.fillMaxSize())
                    else Text(
                        item?.name.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(20.dp))
                LinearProgressIndicator(Modifier.width(132.dp).height(3.dp).clip(RoundedCornerShape(2.dp)), trackColor = Color.White.copy(alpha = 0.18f))
            }
        }
    }
}

private const val ZAP_IN_MILLIS = 120
private const val ZAP_OUT_MILLIS = 260
