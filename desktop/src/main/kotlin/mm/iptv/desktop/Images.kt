/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.Image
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

    fun cached(url: String): ImageBitmap? = cache[url]
    fun isKnown(url: String) = cache.containsKey(url)

    suspend fun load(url: String): ImageBitmap? {
        if (cache.containsKey(url)) return cache[url]
        val img = withContext(Dispatchers.IO) {
            gate.withPermit {
                Http.bytes(url)?.let { bytes ->
                    runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                }
            }
        }
        cache[url] = img
        return img
    }
}

/** Imagen remota; mientras carga (o si falla) muestra las iniciales del nombre. */
@Composable
fun RemoteImage(
    url: String?,
    fallback: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    var bitmap by remember(url) { mutableStateOf(url?.let(Images::cached)) }
    LaunchedEffect(url) {
        if (url != null && bitmap == null && !Images.isKnown(url)) bitmap = Images.load(url)
    }
    val b = bitmap
    if (b != null) {
        Image(b, contentDescription = fallback, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(Brand.Card), contentAlignment = Alignment.Center) {
            Text(
                fallback.split(' ', ':', '|').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
                color = Brand.Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center,
            )
        }
    }
}
