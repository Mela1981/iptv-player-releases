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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Colores de la marca, los mismos de la app Android. */
object Brand {
    val Red = Color(0xFFE10600)
    val RedDark = Color(0xFF8E0400)
    val Black = Color(0xFF050505)
    val Surface = Color(0xFF0E0E10)
    val Card = Color(0xFF17171A)
    val CardHi = Color(0xFF222227)
    val Line = Color(0xFF2A2A2E)
    val Text = Color(0xFFF2F2F2)
    val Muted = Color(0xFFA0A0A8)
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

/** Logo MM IPTV: pantalla roja con botón de reproducir, sobre negro con borde rojo. */
@Composable
fun MmLogo(size: Dp = 40.dp) {
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 48f
        drawRoundRect(Brand.Red, Offset(2 * k, 2 * k), Size(44 * k, 44 * k), CornerRadius(8 * k))
        drawRoundRect(Color(0xFF0B0B0B), Offset(5 * k, 5 * k), Size(38 * k, 38 * k), CornerRadius(6 * k))
        drawRect(Brand.Red, Offset(11 * k, 14 * k), Size(26 * k, 20 * k))
        val p = Path().apply { moveTo(21 * k, 19 * k); lineTo(21 * k, 29 * k); lineTo(29.5f * k, 24 * k); close() }
        drawPath(p, Color.White)
    }
}
