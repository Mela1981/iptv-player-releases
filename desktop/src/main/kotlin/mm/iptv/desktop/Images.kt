/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.Image
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections

/** Carga de logos y carátulas con caché en memoria (máximo 600 imágenes). */
object Images {
    private val cache: MutableMap<String, ImageBitmap?> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap?>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?) = size > 600
        },
    )
    private val gate = Semaphore(6)

    private fun key(url: String, max: Int) = "$max|$url"
    fun cached(url: String, max: Int): ImageBitmap? = cache[key(url, max)]
    private val fallas = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private fun reciente(k: String) = (fallas[k] ?: 0L) > System.currentTimeMillis() - 20_000L
    fun isKnown(url: String, max: Int) = cache.containsKey(key(url, max))
    fun fallando(url: String, max: Int) = reciente(key(url, max))

    /** Baja la imagen y la guarda ya reducida: un póster original puede pesar varios MB en memoria. */
    suspend fun load(url: String, max: Int): ImageBitmap? {
        val k = key(url, max)
        if (cache.containsKey(k)) return cache[k]
        val img = withContext(Dispatchers.IO) {
            gate.withPermit {
                val bytes = try { Http.imagen(url) } catch (e: Exception) { return@withPermit null.also { fallas[k] = System.currentTimeMillis() } }
                fallas.remove(k)
                // Si no existe o no es una imagen, se recuerda para no volver a pedirla
                bytes?.let { runCatching { reducir(org.jetbrains.skia.Image.makeFromEncoded(it), max).toComposeImageBitmap() }.getOrNull() }
                    .also { cache[k] = it }
            }
        }
        return img
    }

    private fun reducir(img: org.jetbrains.skia.Image, max: Int): org.jetbrains.skia.Image {
        if (img.width <= max) return img
        val h = (img.height.toLong() * max / img.width).toInt().coerceAtLeast(1)
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(max, h)
        surface.canvas.drawImageRect(
            img,
            org.jetbrains.skia.Rect.makeWH(img.width.toFloat(), img.height.toFloat()),
            org.jetbrains.skia.Rect.makeWH(max.toFloat(), h.toFloat()),
            org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR),
            null, true,
        )
        val out = surface.makeImageSnapshot()
        surface.close(); img.close()
        return out
    }
}

private val fichas = listOf(0xFF0F7A5A, 0xFF1D55B8, 0xFF6A3DA8, 0xFFB0541A, 0xFF9C2A4B, 0xFF2B7389, 0xFF5B6B1F, 0xFF4A4F8F).map { Color(it) }

/** Color fijo para cada nombre, para los canales que no traen logo. */
fun colorDe(nombre: String): Color = fichas[(nombre.hashCode() and 0x7fffffff) % fichas.size]

/** Imagen remota; aparece con una transición suave. Mientras carga (o si falla) muestra [vacio]. */
@Composable
fun RemoteImage(
    url: String?,
    fallback: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    max: Int = 420,
    alignment: Alignment = Alignment.Center,
    vacio: @Composable () -> Unit = { Iniciales(fallback) },
) {
    var bitmap by remember(url, max) { mutableStateOf(url?.let { Images.cached(it, max) }) }
    val alpha = remember(url, max) { androidx.compose.animation.core.Animatable(if (bitmap != null) 1f else 0f) }
    LaunchedEffect(url, max) {
        if (url == null || bitmap != null) return@LaunchedEffect
        // Un corte de red no deja la imagen en blanco para siempre: se vuelve a pedir un par de veces
        for (intento in 0..2) {
            if (Images.isKnown(url, max) && Images.cached(url, max) == null) break
            if (Images.fallando(url, max)) kotlinx.coroutines.delay(3_000L + intento * 9_000L)
            bitmap = Images.load(url, max) ?: continue
            alpha.animateTo(1f, androidx.compose.animation.core.tween(220))
            break
        }
    }
    val b = bitmap
    Box(modifier, contentAlignment = Alignment.Center) {
        if (b == null) vacio()
        else Image(b, contentDescription = fallback, modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
            contentScale = contentScale, alignment = alignment, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
    }
}

@Composable
private fun Iniciales(nombre: String) {
    Box(Modifier.fillMaxSize().background(Brand.CardHi), contentAlignment = Alignment.Center) {
        Text(iniciales(nombre), color = Brand.Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

/** "TVN" → TVN, "Canal 13" → 13, "Austral TV" → AT. */
fun iniciales(nombre: String): String {
    val p = nombre.split(' ', ':', '|', '-').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
        .let { l -> if (l.size > 1 && l[0].equals("canal", true)) l.drop(1) else l }
    if (p.size == 1) return if (p[0].length <= 4) p[0].uppercase() else p[0].take(1).uppercase()
    return p.take(2).joinToString("") { if (it.all(Char::isDigit)) it.take(2) else it.take(1).uppercase() }
}

/** Logo de un canal: el de la lista, o sus iniciales sobre un color propio. */
@Composable
fun ChannelLogo(ch: Channel, modifier: Modifier, texto: TextUnit = 15.sp) {
    Box(modifier.clip(Brand.Small).background(if (ch.logo == null) colorDe(ch.display) else Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
        RemoteImage(ch.logo, ch.display, Modifier.fillMaxSize().padding(if (ch.logo == null) 0.dp else 5.dp), max = 260) {
            Text(iniciales(ch.display), color = Color.White, fontWeight = FontWeight.Bold, fontSize = texto)
        }
    }
}
