/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

private val PER_MIN: Dp = 5.dp          // 1 hora = 300 dp
private val ROW_H: Dp = 58.dp
private val CH_W: Dp = 230.dp
private const val HOURS = 8

/** Guía de TV en grilla: canales en filas y la programación por horario, como en la app Android. */
@Composable
fun GuideScreen(state: AppState) {
    val all = state.channels
    if (state.loadingLive && all.isEmpty()) { Loading("Cargando canales…"); return }
    if (all.isEmpty()) { Empty("No hay canales", "Toca Actualizar (arriba) o revisa Ajustes → Proveedores."); return }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis() } }
    // La grilla parte en la media hora anterior a ahora
    val start = remember(now / 1_800_000) { now - now % 1_800_000 }
    val end = start + HOURS * 3_600_000L

    var category by remember { mutableStateOf(Config.str("guideCategory", "__fav")) }
    var onlyWithGuide by remember { mutableStateOf(false) }
    val cats = listOf("__fav" to "★ Favoritos", "__all" to "Todos") + state.liveCategories().filter { !state.isLocked(it.id) }.map { it.id to it.name }
    val effective = if (category == "__fav" && all.none { it.id in state.favorites }) "__all" else category
    val rows = remember(effective, all, state.favorites, onlyWithGuide, state.epgVersion) {
        val base = when (effective) {
            "__fav" -> all.filter { it.id in state.favorites }
            "__all" -> all.filter { !state.isLocked(it.categoryId) }
            else -> all.filter { it.categoryId == effective }
        }
        if (onlyWithGuide) base.filter { Epg.programsFor(it.name) != null } else base
    }
    val hScroll = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        // Filtros
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            Chip("Solo con guía", onlyWithGuide) { onlyWithGuide = !onlyWithGuide }
            Spacer(Modifier.width(14.dp))
            cats.forEach { (id, name) ->
                Chip(name, id == effective) { category = id; Config.setStr("guideCategory", id) }
                Spacer(Modifier.width(6.dp))
            }
        }
        // Encabezado de horas
        Row(Modifier.fillMaxWidth().height(34.dp).background(Brand.Surface)) {
            Box(Modifier.width(CH_W).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                Text(SimpleDateFormat("EEEE d 'de' MMMM").format(Date(now)).replaceFirstChar { it.uppercase() }, color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
            }
            TimeHeader(start, now, hScroll)
        }
        if (rows.isEmpty()) {
            Empty("Sin canales aquí", if (onlyWithGuide) "Ningún canal de este grupo tiene guía. Activa más países en Ajustes → Guía de TV." else "Prueba con otro grupo.")
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.id }) { ch -> GuideRow(state, ch, rows, start, end, now, hScroll) }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (on) Color.White else Brand.Muted, fontSize = 14.sp, maxLines = 1,
        modifier = Modifier.background(if (on) Brand.Red else Brand.Card, Brand.Small).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun TimeHeader(start: Long, now: Long, scroll: ScrollState) {
    val fmt = remember { SimpleDateFormat("HH:mm") }
    Box(Modifier.fillMaxHeight().horizontalScroll(scroll)) {
        Box(Modifier.width(PER_MIN * (HOURS * 60)).fillMaxHeight()) {
            for (i in 0 until HOURS * 2) {
                val t = start + i * 1_800_000L
                Text(fmt.format(Date(t)), color = Brand.Text, fontSize = 13.sp, modifier = Modifier.offset(x = PER_MIN * (i * 30) + 6.dp).align(Alignment.CenterStart))
            }
            NowLine(start, now, Modifier.fillMaxHeight())
        }
    }
}

@Composable
private fun NowLine(start: Long, now: Long, modifier: Modifier) {
    val min = ((now - start) / 60_000f)
    Box(modifier.offset(x = PER_MIN * min).width(2.dp).background(Brand.Red))
}

@Composable
private fun GuideRow(state: AppState, ch: Channel, queue: List<Channel>, start: Long, end: Long, now: Long, scroll: ScrollState) {
    val programs = state.programsFor(ch).filter { it.end > start && it.start < end }
    val fmt = remember { SimpleDateFormat("HH:mm") }
    Row(Modifier.fillMaxWidth().height(ROW_H).border(0.5.dp, Brand.Line)) {
        Row(
            Modifier.width(CH_W).fillMaxHeight().background(Brand.Surface).clickable { state.playChannel(ch, queue) }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(ch.number.toString(), color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
            RemoteImage(ch.logo, ch.display, Modifier.size(width = 52.dp, height = 34.dp).clip(Brand.Small))
            Text(ch.display, color = Brand.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxHeight().horizontalScroll(scroll)) {
            Box(Modifier.width(PER_MIN * (HOURS * 60)).fillMaxHeight()) {
                if (programs.isEmpty()) {
                    Box(Modifier.width(PER_MIN * (HOURS * 60)).fillMaxHeight().padding(3.dp).background(Brand.Card, Brand.Small).clickable { state.playChannel(ch, queue) }, contentAlignment = Alignment.CenterStart) {
                        Text("Sin información de la guía", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                programs.forEach { p ->
                    val s = maxOf(p.start, start)
                    val e = minOf(p.end, end)
                    val x = PER_MIN * ((s - start) / 60_000f)
                    val w = PER_MIN * ((e - s) / 60_000f)
                    val live = p.start <= now && p.end > now
                    Box(
                        Modifier.offset(x = x).width(w).fillMaxHeight().padding(2.dp)
                            .background(if (live) Brand.RedDark else Brand.Card, Brand.Small)
                            .clickable { state.playChannel(ch, queue) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Column {
                            Text(p.title, color = Brand.Text, fontSize = 13.sp, fontWeight = if (live) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${fmt.format(Date(p.start))} - ${fmt.format(Date(p.end))}", color = Brand.Muted, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
                NowLine(start, now, Modifier.fillMaxHeight())
            }
        }
    }
}
