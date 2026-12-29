/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

/** Margen lateral de todas las secciones. */
val Margen = 32.dp
val Pildora = RoundedCornerShape(50)

/** Superficie que se puede tocar: se aclara y muestra un borde blanco al pasar el mouse o con el teclado. */
@Composable
fun Modifier.tocable(
    shape: Shape = Brand.Shape,
    fondo: Color = Color.Transparent,
    encima: Color = Brand.CardHi,
    borde: Boolean = true,
    onHover: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val src = remember { MutableInteractionSource() }
    val hover by src.collectIsHoveredAsState()
    val foco by src.collectIsFocusedAsState()
    val color by animateColorAsState(if (hover || foco) encima else fondo)
    if (onHover != null) LaunchedEffect(hover) { if (hover) { delay(140); onHover() } }
    return this
        .clip(shape)
        .background(color)
        .then(if (borde) Modifier.border(2.dp, if (hover || foco) Color(0xD9FFFFFF) else Color.Transparent, shape) else Modifier)
        .pointerHoverIcon(PointerIcon.Hand)
        .clickable(src, androidx.compose.foundation.LocalIndication.current, onClick = onClick)
}

fun hhmm(ms: Long): String = SimpleDateFormat("HH:mm").format(Date(ms))

private val DIAS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

/** Los nombres van aquí porque el Java que se incluye en el instalador solo trae los de inglés. */
fun fechaLarga(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    .let { "${DIAS[it.dayOfWeek.value - 1]} ${it.dayOfMonth} de ${MESES[it.monthValue - 1]}" }

/** Hora actual, se mueve cada minuto. */
@Composable
fun ahora(): Long {
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - t % 60_000L + 50); t = System.currentTimeMillis() } }
    return t
}

@Composable
fun Reloj() {
    val t = ahora()
    Column(horizontalAlignment = Alignment.End) {
        Text(hhmm(t), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
        Text(fechaLarga(t), color = Brand.Muted, fontSize = 12.sp, lineHeight = 15.sp)
    }
}

/** Botón principal (rojo) o secundario (gris). */
@Composable
fun Boton(texto: String, icono: ImageVector? = null, principal: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.tocable(Pildora, if (principal) Brand.Red else Color(0x33FFFFFF), if (principal) Color(0xFFFF241D) else Color(0x4DFFFFFF), borde = false, onClick = onClick)
            .padding(start = if (icono != null) 18.dp else 22.dp, end = 22.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icono != null) { Icon(icono, null, tint = Color.White, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
        Text(texto, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Botón redondo de solo icono. */
@Composable
fun BotonRedondo(icono: ImageVector, nombre: String, tinte: Color = Color.White, fondo: Color = Color(0x33FFFFFF), lado: Dp = 44.dp, onClick: () -> Unit) {
    Box(Modifier.size(lado).tocable(CircleShape, fondo, Color(0x59FFFFFF), borde = false, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icono, nombre, tint = tinte, modifier = Modifier.size(lado / 2))
    }
}

/** Opciones en línea: la elegida va en blanco, como un selector. */
@Composable
fun <T> Pestanas(opciones: List<Pair<T, String>>, actual: T, onSelect: (T) -> Unit) {
    Row(Modifier.clip(Pildora).background(Brand.Card).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        opciones.forEach { (v, nombre) ->
            val on = v == actual
            Text(
                nombre, color = if (on) Color.Black else Brand.Muted, fontSize = 14.sp, maxLines = 1,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.tocable(Pildora, if (on) Color.White else Color.Transparent, if (on) Color.White else Brand.CardHi, borde = false) { onSelect(v) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, grande: Boolean = false) {
    val src = remember { MutableInteractionSource() }
    val foco by src.collectIsFocusedAsState()
    val letra = if (grande) 20.sp else 14.sp
    // Mientras se escribe aquí, las letras no deben actuar como atajos del reproductor
    DisposableEffect(foco) { PlayerKeys.escribiendo = foco; onDispose { PlayerKeys.escribiendo = false } }
    BasicTextField(
        value, onChange, modifier, singleLine = true, interactionSource = src,
        textStyle = TextStyle(color = Brand.Text, fontSize = letra), cursorBrush = SolidColor(Brand.Red),
        decorationBox = { campo ->
            Row(
                Modifier.clip(Pildora).background(Brand.Card).border(1.5.dp, if (foco) Color(0xB3FFFFFF) else Brand.Line, Pildora)
                    .padding(horizontal = if (grande) 22.dp else 14.dp, vertical = if (grande) 15.dp else 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = Brand.Muted, modifier = Modifier.size(if (grande) 26.dp else 18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, color = Brand.Muted, fontSize = letra, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    campo()
                }
                if (value.isNotEmpty()) Icon(Icons.Filled.Close, "Borrar", tint = Brand.Muted,
                    modifier = Modifier.size(18.dp).pointerHoverIcon(PointerIcon.Hand).clickable { onChange("") })
            }
        },
    )
}

/** Barra fina de avance. */
@Composable
fun Avance(p: Float, modifier: Modifier = Modifier, alto: Dp = 3.dp, fondo: Color = Color(0x33FFFFFF)) {
    Box(modifier.height(alto).clip(Pildora).background(fondo)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0f, 1f)).background(Brand.Red))
    }
}

/** Barra para arrastrar (volumen, posición): fina, con un punto blanco que aparece al pasar el mouse. */
@Composable
fun Deslizador(valor: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = Color.White, onEnd: () -> Unit = {}) {
    val src = remember { MutableInteractionSource() }
    val hover by src.collectIsHoveredAsState()
    val cambiar by rememberUpdatedState(onChange)
    val fin by rememberUpdatedState(onEnd)
    BoxWithConstraints(
        modifier.height(24.dp).hoverable(src).pointerHoverIcon(PointerIcon.Hand).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val abajo = awaitFirstDown()
                    cambiar((abajo.position.x / size.width).coerceIn(0f, 1f))
                    drag(abajo.id) { it.consume(); cambiar((it.position.x / size.width).coerceIn(0f, 1f)) }
                    fin()
                }
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        val v = valor.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(if (hover) 6.dp else 4.dp).clip(Pildora).background(Color(0x33FFFFFF))) { Box(Modifier.fillMaxHeight().fillMaxWidth(v).background(color)) }
        Box(Modifier.offset(x = (maxWidth - 14.dp) * v).size(14.dp).clip(CircleShape).background(if (hover) Color.White else Color.Transparent))
    }
}

fun Program.avance(now: Long): Float = ((now - start).toFloat() / (end - start).coerceAtLeast(1L)).coerceIn(0f, 1f)

@Composable
fun TituloFila(titulo: String, onMore: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(start = Margen - 10.dp, top = 22.dp, bottom = 6.dp)
            .then(if (onMore != null) Modifier.tocable(Brand.Small, borde = false, onClick = onMore) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (onMore != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Ver más", tint = Brand.Muted, modifier = Modifier.size(24.dp))
    }
}

/** Fila que se desliza de lado, con flechas al pasar el mouse. */
@Composable
fun Fila(titulo: String, onMore: (() -> Unit)? = null, contenido: LazyListScope.() -> Unit) {
    val lista = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val src = remember { MutableInteractionSource() }
    val hover by src.collectIsHoveredAsState()
    fun mover(s: Int) { scope.launch { lista.animateScrollBy(s * lista.layoutInfo.viewportSize.width * 0.8f) } }
    Column(Modifier.hoverable(src)) {
        TituloFila(titulo, onMore)
        Box(Modifier.fillMaxWidth()) {
            LazyRow(state = lista, contentPadding = PaddingValues(horizontal = Margen, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), content = contenido)
            Flecha(hover && lista.canScrollBackward, true, Modifier.align(Alignment.CenterStart)) { mover(-1) }
            Flecha(hover && lista.canScrollForward, false, Modifier.align(Alignment.CenterEnd)) { mover(1) }
        }
    }
}

@Composable
fun Flecha(visible: Boolean, izquierda: Boolean, modifier: Modifier, onClick: () -> Unit) {
    AnimatedVisibility(visible, modifier.padding(horizontal = 10.dp), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.size(46.dp).tocable(CircleShape, Color(0xE622252D), Color(0xFF3A3E49), onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(if (izquierda) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight, if (izquierda) "Anterior" else "Siguiente", tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}

/** Póster de película o serie: crece un poco al pasar el mouse y muestra el nombre. */
@Composable
fun Poster(url: String?, title: String, rating: String, favorite: Boolean, modifier: Modifier = Modifier, conNombre: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hover by src.collectIsHoveredAsState()
    val foco by src.collectIsFocusedAsState()
    val on = hover || foco
    val escala by animateFloatAsState(if (on) 1.04f else 1f)
    val forma = RoundedCornerShape(12.dp)
    Column(modifier) {
        Box(
            Modifier.scale(escala).fillMaxWidth().aspectRatio(2f / 3f).clip(forma).background(Brand.Card)
                .border(2.dp, if (on) Color.White else Color(0x14FFFFFF), forma)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(src, null, onClick = onClick),
        ) {
            RemoteImage(url, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Brand.CardHi, Brand.Card))).padding(10.dp), contentAlignment = Alignment.Center) {
                    Text(title, color = Brand.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
            }
            if (on) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xE6000000)))) {
                Box(Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape).background(Brand.Red), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                if (!conNombre) Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
            }
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Puntaje(rating)
                if (favorite) Icon(Icons.Filled.Star, "En tu Biblioteca", tint = Brand.Red, modifier = Modifier.padding(start = 4.dp).size(20.dp))
            }
        }
        if (conNombre) Text(title, color = if (on) Color.White else Brand.Text.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp))
    }
}

@Composable
fun Puntaje(rating: String) {
    val r = rating.replace(',', '.').toDoubleOrNull() ?: return
    if (r <= 0 || r > 10) return
    Text("★ %.1f".format(r), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xCC000000)).padding(horizontal = 7.dp, vertical = 2.dp))
}
