/*
 * MM IPTV — "Ahora en Chile" y consultas de canales y guía para el Inicio y la voz.
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Category
import app.opentv.data.model.Channel
import app.opentv.data.model.Programme
import app.opentv.data.model.StreamKind
import app.opentv.data.model.shownName
import app.opentv.data.parser.ChannelNameNormalizer
import app.opentv.voice.VoiceCommand
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Un canal y lo que está dando (null si la guía no lo trae). */
internal data class LiveNowItem(val channel: Channel, val programme: Programme?, val atMillis: Long)

private const val MAX_NOW = 14
private const val MAX_LOOKUPS = 60

/** Los canales nacionales primero, en este orden; el resto por nombre. Claves de [VoiceCommand.channelKey]. */
private val NATIONAL = listOf("tvn", "mega", "chilevision", "13", "lared", "tv+", "24horas", "cnnchile", "13c", "tnt sports", "tvchile")
    .map { it.replace(" ", "") }

private fun nationalRank(channel: Channel): Int =
    NATIONAL.indexOf(VoiceCommand.channelKey(channel.shownName)).let { if (it < 0) NATIONAL.size else it }

/** Canales que se pueden mostrar: respeta lo oculto, lo apagado, el PIN y deja fuera lo de adultos. */
internal class VisibleLive(private val graph: ServiceLocator.Graph, categories: List<Category>) {
    private val settings = graph.settings
    private val shown = categories.filterNot { c ->
        val key = ChannelNameNormalizer.normalize(c.name).groupKey.ifEmpty { c.id }
        val keys = setOf(key, c.id)
        ADULT_NAME.containsMatchIn(c.name) ||
            (!settings.hiddenUnlocked.value && keys.any { it in settings.hiddenCategories.value }) ||
            keys.any { it in settings.userHiddenLiveCategories.value } ||
            AppSettings.categoryKey(c.sourceId, c.id) in settings.offCategories.value
    }
    private val shownKeys = shown.map { it.sourceId to it.id }.toSet()
    private val knownKeys = categories.map { it.sourceId to it.id }.toSet()
    private val chileKeys = shown.filter { "chile" in liveSortKey(it.name) }.map { it.sourceId to it.id }.toSet()

    fun isChilean(channel: Channel) = (channel.sourceId to channel.categoryId) in chileKeys

    private fun allowed(channel: Channel): Boolean {
        val key = channel.sourceId to channel.categoryId
        // Sin categoría conocida (algunas listas M3U) no hay nada que ocultar
        return key in shownKeys || key !in knownKeys
    }

    suspend fun chilean(): List<Channel> {
        if (chileKeys.isEmpty()) return emptyList()
        return best(graph.database.channels().observeInCategories(chileKeys.map { it.second }.distinct()).first().filter(::isChilean))
    }

    /** Todos, los chilenos primero para que ganen cuando hay nombres repetidos. */
    suspend fun all(): List<Channel> =
        best(graph.database.channels().observe(null, null).first().filter(::allowed)).sortedByDescending(::isChilean)

    /** Un canal por nombre: el de mejor calidad, de Chile si lo hay. */
    private fun best(channels: List<Channel>): List<Channel> =
        channels.groupBy { it.groupKey.ifEmpty { it.id.toString() } to isChilean(it) }
            .map { (_, same) -> same.maxBy { it.qualityRank } }

    companion object {
        suspend fun load(graph: ServiceLocator.Graph) =
            VisibleLive(graph, graph.database.categories().allByKind(StreamKind.LIVE))
    }
}

private suspend fun loadLiveNow(graph: ServiceLocator.Graph): List<LiveNowItem> {
    val now = System.currentTimeMillis()
    return VisibleLive.load(graph).chilean()
        .sortedWith(compareBy<Channel>(::nationalRank).thenBy { liveSortKey(it.shownName) })
        .take(MAX_LOOKUPS)
        .map { LiveNowItem(it, graph.epgRepository.nowNext(it.epgCandidates, now).first, now) }
        // Sin guía solo se muestran los nacionales, como "En vivo"
        .filter { it.programme != null || nationalRank(it.channel) < NATIONAL.size }
        .sortedBy { it.programme == null }
        .take(MAX_NOW)
}

/** Se actualiza cada minuto; mientras la lista del proveedor no esté, se reintenta más seguido. */
@Composable
internal fun rememberLiveNow(enabled: Boolean): List<LiveNowItem> {
    val graph = ServiceLocator.get(LocalContext.current)
    val settings = graph.settings
    val rules = listOf(
        settings.hiddenUnlocked.value, settings.hiddenCategories.value,
        settings.userHiddenLiveCategories.value, settings.offCategories.value,
    )
    val items by produceState(if (enabled && HomeSnapshot.liveNowRules == rules) HomeSnapshot.liveNow else emptyList(), enabled) {
        if (!enabled) { value = emptyList(); return@produceState }
        while (true) {
            try {
                value = withContext(Dispatchers.IO) { loadLiveNow(graph) }
                HomeSnapshot.liveNow = value
                HomeSnapshot.liveNowRules = rules
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // La base puede estar ocupada con una sincronización: se intenta en la próxima vuelta
            }
            delay(if (value.isEmpty()) 15_000L else 60_000L)
        }
    }
    return items
}

@Composable
internal fun LiveNowRow(items: List<LiveNowItem>, edge: Dp, onPlay: (Channel) -> Unit, onMore: () -> Unit) {
    Column {
        RowTitle(stringResource(R.string.home_now_chile), edge, onMore)
        LazyRow(
            contentPadding = PaddingValues(horizontal = edge, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.channel.id }) { LiveNowCard(it) { onPlay(it.channel) } }
        }
    }
}

@Composable
private fun LiveNowCard(item: LiveNowItem, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.width(236.dp).height(112.dp).clip(shape).background(Color(0xFF1C1F26))
            .focusRing(shape).remembersFocus("now:${item.channel.id}").clickable(onClick = onClick),
    ) {
        Row(Modifier.weight(1f).padding(start = 10.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(item.channel, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.programme?.title ?: item.channel.shownName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.programme != null) {
                    Text(
                        item.channel.shownName,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA7ABB5),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE10600)))
            Spacer(Modifier.width(6.dp))
            val left = item.programme?.let { ((it.endUtcMillis - item.atMillis + 59_999) / 60_000).toInt() }
            Text(
                if (left != null) stringResource(R.string.home_now_left, left) else stringResource(R.string.home_now_live),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFD0D3DA),
            )
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x22FFFFFF))) {
            item.programme?.let {
                Box(Modifier.fillMaxHeight().fillMaxWidth(it.progressAt(item.atMillis)).background(Color(0xFFE10600)))
            }
        }
    }
}

@Composable
internal fun ChannelLogo(channel: Channel, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF)),
        contentAlignment = Alignment.Center,
    ) {
        if (channel.logoUrl.isNullOrBlank()) {
            Icon(Icons.Filled.LiveTv, null, tint = Color.White, modifier = Modifier.size(size / 2))
        } else {
            AsyncImage(
                model = channel.logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(5.dp),
            )
        }
    }
}
