/*
 * MM IPTV — logo de la app, con la marca PRO cuando hay una licencia pagada. GPL-3.0-or-later.
 */
package app.opentv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opentv.R
import app.opentv.licencia.Licencia
import app.opentv.licencia.LicenciaRules

@Composable
internal fun MarcaMm(size: Dp) {
    val licencia by Licencia.guardada.collectAsState()
    // Al vencer cambia "completa", y con eso se vuelve a mirar si sigue siendo PRO
    val completa by Licencia.completa.collectAsState()
    val pro = completa && LicenciaRules.esPro(licencia, System.currentTimeMillis())
    Box {
        Image(painterResource(R.drawable.ic_mm_logo), if (pro) "MM IPTV PRO" else "MM IPTV", Modifier.size(size))
        if (pro) {
            Text(
                "PRO",
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 9.dp, y = 5.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(5.dp))
                    .padding(1.dp)
                    .background(Color.White, RoundedCornerShape(4.dp))
                    .padding(horizontal = 3.dp),
                color = Color.Black,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}
