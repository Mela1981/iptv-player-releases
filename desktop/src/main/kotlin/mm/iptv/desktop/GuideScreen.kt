/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val PER_MIN: Dp = 5.6.dp        // 1 hora = 336 dp
private val ROW_H: Dp = 62.dp
private val CH_W: Dp = 244.dp
private const val HOURS = 8

/** Guía en grilla: canales en filas y la programación por horario, como en Android. */
@Composable
fun GuideGrid(state: AppState, rows: List<Channel>, activo: String?, onHover: (Channel) -> Unit) {
    val now = ahora()
    // La grilla parte en la media hora anterior a ahora
    val start = remember(now / 1_800_000) { now - now % 1_800_000 }
    val end = start + HOURS * 3_600_000L
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val hora = with(LocalDensity.current) { (PER_MIN * 60).toPx() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(CH_W), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondo(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Una hora antes", lado = 28.dp, fondo = Brand.Card) { scope.launch { scroll.animateScrollBy(-hora) } }
                Text("Ahora", color = Brand.Text, fontSize = 13.sp, modifier = Modifier.tocable(Pildora, Brand.Card, borde = false) { scope.launch { scroll.animateScrollTo(0) } }.padding(horizontal = 12.dp, vertical = 5.dp))
                BotonRedondo(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Una hora después", lado = 28.dp, fondo = Brand.Card) { scope.launch { scroll.animateScrollBy(hora) } }
            }
            Box(Modifier.fillMaxHeight().horizontalScroll(scroll)) {
                Box(Modifier.width(PER_MIN * (HOURS * 60)).fillMaxHeight()) {
                    for (i in 0 until HOURS * 2) Text(hhmm(start + i * 1_800_000L), color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.offset(x = PER_MIN * (i * 30) + 8.dp).align(Alignment.CenterStart))
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(rows, key = { it.id }) { ch -> GuideRow(state, ch, rows, start, end, now, scroll, ch.id == activo) { onHover(ch) } }
        }
    }
}

@Composable
private fun GuideRow(state: AppState, ch: Channel, queue: List<Channel>, start: Long, end: Long, now: Long, scroll: ScrollState, activo: Boolean, onHover: () -> Unit) {
    val programs = state.programsFor(ch).filter { it.end > start && it.start < end }
    Row(Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 2.dp)) {
        Row(
            Modifier.width(CH_W - 4.dp).fillMaxHeight().tocable(Brand.Small, if (activo) Brand.CardHi else Brand.Card, onHover = onHover) { state.playChannel(ch, queue) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(4.dp).height(30.dp).clip(Pildora).background(if (activo) Brand.Red else Color.Transparent))
            Text(ch.number.toString(), color = Brand.Muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(46.dp).padding(start = 8.dp))
            ChannelLogo(ch, Modifier.size(width = 54.dp, height = 38.dp), 13.sp)
            Text(ch.display, color = Color.White, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp))
        }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.fillMaxHeight().horizontalScroll(scroll)) {
            Box(Modifier.width(PER_MIN * (HOURS * 60)).fillMaxHeight()) {
                if (programs.isEmpty()) Box(
                    Modifier.fillMaxSize().tocable(Brand.Small, Brand.Surface, onHover = onHover) { state.playChannel(ch, queue) }, contentAlignment = Alignment.CenterStart,
                ) { Text("Sin información de la guía", color = Color(0xFF6B6F79), fontSize = 13.sp, modifier = Modifier.padding(start = 14.dp)) }
                programs.forEach { p ->
                    val s = maxOf(p.start, start)
                    val e = minOf(p.end, end)
                    val live = p.start <= now && p.end > now
                    Box(
                        Modifier.offset(x = PER_MIN * ((s - start) / 60_000f)).width(PER_MIN * ((e - s) / 60_000f)).fillMaxHeight().padding(end = 3.dp)
                            .tocable(Brand.Small, if (live) Brand.CardHi else Brand.Card, if (live) Color(0xFF323640) else Brand.CardHi, onHover = onHover) { state.playChannel(ch, queue) },
                    ) {
                        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp)) {
                            Text(p.title, color = if (live) Color.White else Color(0xFFC4C7CF), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${hhmm(p.start)} a ${hhmm(p.end)}", color = Brand.Muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
                        }
                        // Avance del programa medido sobre lo que se ve en la grilla
                        if (live) Avance((now - s).toFloat() / (e - s).coerceAtLeast(1L), Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 4.dp), 3.dp, Color.Transparent)
                    }
                }
                Box(Modifier.offset(x = PER_MIN * ((now - start) / 60_000f)).width(2.dp).fillMaxHeight().background(Brand.Red))
            }
        }
    }
}
