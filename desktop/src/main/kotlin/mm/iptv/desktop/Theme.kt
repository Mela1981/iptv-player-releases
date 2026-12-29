/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Colores de la marca, los mismos de la app Android. */
object Brand {
    val Red = Color(0xFFE10600)
    val RedDark = Color(0xFF8E0400)
    val Black = Color(0xFF0A0B0E)
    val Surface = Color(0xFF0D0E12)
    val Card = Color(0xFF15171C)
    val CardHi = Color(0xFF22252D)
    val Line = Color(0xFF2A2A2E)
    val Text = Color(0xFFF2F2F2)
    val Muted = Color(0xFFA7ABB5)
    val Green = Color(0xFF3FBF6A)
    val Shape = RoundedCornerShape(14.dp)
    val Small = RoundedCornerShape(10.dp)
}

@Composable
fun MmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Brand.Red,
            onPrimary = Color.White,
            secondary = Brand.Red,
            background = Brand.Black,
            onBackground = Brand.Text,
            surface = Brand.Surface,
            onSurface = Brand.Text,
            surfaceVariant = Brand.Card,
            onSurfaceVariant = Brand.Muted,
            outline = Brand.Line,
            error = Color(0xFFFF6B6B),
        ),
        content = content,
    )
}

/** Logo MM IPTV: televisor con antena y la M, el mismo de la app Android. */
@Composable
fun MmLogo(size: Dp = 40.dp, fondo: Boolean = true) {
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 512f
        if (fondo) drawRoundRect(Color(0xFF0B0B0D), size = this.size, cornerRadius = CornerRadius(115 * k))
        fun trazo(w: Float) = Stroke(w * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(Path().apply { moveTo(186 * k, 104 * k); lineTo(256 * k, 184 * k); lineTo(326 * k, 104 * k) }, Color.White, style = trazo(26f))
        drawRoundRect(Color.White, Offset(92 * k, 184 * k), Size(328 * k, 230 * k), CornerRadius(44 * k), style = trazo(28f))
        drawPath(
            Path().apply { moveTo(180 * k, 354 * k); lineTo(180 * k, 244 * k); lineTo(256 * k, 316 * k); lineTo(332 * k, 244 * k); lineTo(332 * k, 354 * k) },
            Brand.Red, style = trazo(42f),
        )
    }
}
