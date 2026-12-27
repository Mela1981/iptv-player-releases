/*
 * MM IPTV para Windows. GPL-3.0-or-later (basado en OpenTV).
 */
package mm.iptv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Lo último que dijo el servicio sobre el código de este equipo. Mismas reglas que en Android. */
data class LicenciaGuardada(
    val codigo: String, val estado: String, val tipo: String, val vence: String, val gracia: Int, val revisadaMillis: Long,
)

object LicenciaRules {
    const val DIA = 86_400_000L
    const val DIAS_SIN_INTERNET = 7

    /** Días que se puede usar la app sin licencia desde la primera vez que se abre. */
    const val DIAS_GRATIS = 3
    /** Antes de esta fecha el reloj del equipo está mal (algunos TV Box parten en 1970): el plazo no empieza. */
    const val RELOJ_MINIMO = 1_796_083_200_000L // 01-12-2026

    /** Tiempo gratis que queda. [visto] es la hora más tarde que se ha visto: atrasar el reloj no da más días. */
    fun gratisRestante(desde: Long, visto: Long, ahora: Long): Long =
        if (desde <= 0L) DIAS_GRATIS * DIA else (DIAS_GRATIS * DIA - (maxOf(visto, ahora) - desde)).coerceIn(0L, DIAS_GRATIS * DIA)

    /**
     * Inicio del plazo gratis después de preguntar al servicio cuánto lleva [usado] este equipo.
     * Solo puede adelantarlo: reinstalar no da más días y una respuesta rara tampoco.
     */
    fun inicioGratis(desde: Long, usado: Long, ahora: Long): Long =
        minOf(if (desde <= 0L) ahora else desde, ahora - usado.coerceIn(0L, DIAS_GRATIS * DIA))

    private fun quedan(gratis: Long): String =
        if (gratis <= DIA) "queda menos de 1 día" else "quedan ${(gratis + DIA - 1) / DIA} días"

    fun avisoGratis(gratis: Long): String? =
        if (gratis <= 0L) null
        else "Te ${quedan(gratis)} de la versión gratis de MM IPTV. Con una licencia la sigues usando, con todas las funciones."

    /** Si el logo lleva PRO: licencia pagada y vigente. Los códigos de prueba no cuentan. */
    fun esPro(l: LicenciaGuardada?, ahora: Long): Boolean =
        l != null && !l.tipo.startsWith("Prueba") && completa(l, ahora)

    /** Título de una licencia vigente. */
    fun titulo(l: LicenciaGuardada): String =
        if (l.tipo.startsWith("Prueba")) "Prueba activada" else "Versión de pago activada"

    fun normalizar(codigo: String) = codigo.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(12)
    fun bonito(codigo: String) = normalizar(codigo).chunked(4).joinToString("-")

    fun diasRestantes(vence: String, hoy: LocalDate): Int? =
        if (vence.isBlank()) null else runCatching { ChronoUnit.DAYS.between(hoy, LocalDate.parse(vence)).toInt() }.getOrNull()

    fun completa(l: LicenciaGuardada?, ahora: Long, hoy: LocalDate = LocalDate.now()): Boolean {
        if (l == null || (l.estado != "activa" && l.estado != "gracia")) return false
        val edad = ahora - l.revisadaMillis
        if (edad < -DIA || edad > DIAS_SIN_INTERNET * DIA) return false
        val dias = diasRestantes(l.vence, hoy) ?: return true
        return dias >= -l.gracia
    }

    fun describir(l: LicenciaGuardada?, ahora: Long, gratis: Long, hoy: LocalDate = LocalDate.now()): String {
        if (l == null) return if (gratis > 0L) "Versión gratis: te ${quedan(gratis)}."
            else "Tus $DIAS_GRATIS días gratis terminaron. Escribe tu código de licencia para seguir usando MM IPTV."
        val sigue = if (gratis > 0L) "Por ahora sigues con la versión gratis." else "Reactívala o escribe otro código para seguir usando MM IPTV."
        val fecha = l.vence.split("-").reversed().joinToString("-")
        val dias = diasRestantes(l.vence, hoy)
        val ok = completa(l, ahora, hoy)
        return when {
            l.estado == "pausada" -> "Tu licencia está pausada. $sigue"
            l.estado == "otro_equipo" -> "Este código ya se usa en otro equipo. $sigue"
            l.estado == "no_existe" -> "Este código ya no es válido. $sigue"
            ok && dias == null -> "${titulo(l)}. Licencia ${l.tipo.lowercase()}, no vence."
            ok && dias!! >= 0 -> "${titulo(l)}. Licencia ${l.tipo.lowercase()}, vence el $fecha."
            ok -> "Tu licencia venció el $fecha. Renuévala pronto para seguir usando MM IPTV."
            dias != null && dias < 0 -> "Tu licencia venció el $fecha. $sigue"
            else -> "Hace más de $DIAS_SIN_INTERNET días que no se puede confirmar tu licencia. Conéctate a internet y toca Volver a revisar."
        }
    }

    fun aviso(l: LicenciaGuardada?, ahora: Long, hoy: LocalDate = LocalDate.now()): String? {
        if (l == null || !completa(l, ahora, hoy)) return null
        val dias = diasRestantes(l.vence, hoy) ?: return null
        return when {
            dias > 7 -> null
            dias > 1 -> "Tu licencia de MM IPTV vence en $dias días. Renuévala para seguir usando la app."
            dias == 1 -> "Tu licencia de MM IPTV vence mañana. Renuévala para seguir usando la app."
            dias == 0 -> "Tu licencia de MM IPTV vence hoy. Renuévala para seguir usando la app."
            else -> "Tu licencia de MM IPTV venció. Tienes unos días más para renovarla antes de que la app pida licencia."
        }
    }
}

/** El código solo habilita las funciones completas de la app. No trae listas, servidores ni usuarios. */
object Licencia {
    const val URL = "https://licencias.mme.cl/v1/estado"

    var guardada by mutableStateOf(leer())
        private set
    var completa by mutableStateOf(LicenciaRules.completa(guardada, System.currentTimeMillis()))
        private set
    /** Sin licencia vigente y sin días gratis: solo se muestra la pantalla de licencia. */
    var bloqueada by mutableStateOf(false)
        private set

    val gratisRestante: Long
        get() = LicenciaRules.gratisRestante(numero("gratisDesde"), numero("gratisVisto"), System.currentTimeMillis())

    private fun numero(clave: String) = Config.str(clave).toLongOrNull() ?: 0L

    /** Avanza el plazo gratis y decide si hay que pedir la licencia. */
    fun evaluar() {
        val ahora = System.currentTimeMillis()
        if (ahora >= LicenciaRules.RELOJ_MINIMO) {
            if (numero("gratisDesde") == 0L) { Config.setStr("gratisDesde", "$ahora"); Config.setStr("gratisVisto", "$ahora") }
            else if (ahora - numero("gratisVisto") > 600_000L) Config.setStr("gratisVisto", "$ahora")
        }
        completa = LicenciaRules.completa(guardada, ahora)
        bloqueada = !completa && gratisRestante <= 0L
    }

    /** Texto del aviso que se muestra sobre cualquier pantalla. */
    var aviso by mutableStateOf<String?>(null)

    fun permite(funcion: String): Boolean {
        if (completa) return true
        aviso = "$funcion: esta función es parte de la licencia. La versión gratis no la incluye."
        return false
    }

    private fun leer(): LicenciaGuardada? {
        val j = runCatching { JSONObject(Config.str("licencia")) }.getOrNull() ?: return null
        return LicenciaGuardada(j.optString("codigo"), j.optString("estado"), j.optString("tipo"), j.optString("vence"), j.optInt("gracia"), j.optLong("revisada"))
            .takeIf { it.codigo.isNotBlank() }
    }

    private fun guardar(l: LicenciaGuardada) {
        Config.setStr(
            "licencia",
            JSONObject().put("codigo", l.codigo).put("estado", l.estado).put("tipo", l.tipo).put("vence", l.vence)
                .put("gracia", l.gracia).put("revisada", l.revisadaMillis).toString(),
        )
        publicar(l)
    }

    private fun publicar(l: LicenciaGuardada?) {
        guardada = l
        evaluar()
    }

    suspend fun activar(texto: String): String? {
        val codigo = LicenciaRules.normalizar(texto)
        if (codigo.length != 12) return "El código tiene 12 letras y números. Revísalo."
        val r = consultar(codigo) ?: return "No se pudo revisar el código. Revisa tu internet e inténtalo de nuevo."
        return when (r.estado) {
            "activa", "gracia" -> { guardar(r); null }
            "vencida" -> "Ese código está vencido. Renuévalo y vuelve a escribirlo."
            "pausada" -> "Ese código está pausado."
            "otro_equipo" -> "Ese código ya se usa en otro equipo."
            else -> "Ese código no es válido. Revísalo."
        }
    }

    suspend fun revisar(alAbrir: Boolean = false): Boolean {
        if (alAbrir && !completa) revisarGratis()
        val actual = guardada ?: run { if (alAbrir) avisar(); return true }
        val r = consultar(actual.codigo)
        if (guardada?.codigo != actual.codigo) return true
        if (r != null) guardar(if (r.tipo.isBlank()) r.copy(tipo = actual.tipo, vence = actual.vence, gracia = actual.gracia) else r)
        else publicar(actual)
        if (alAbrir) avisar()
        return r != null
    }

    private fun avisar() {
        val hoy = LocalDate.now().toString()
        if (Config.str("licenciaAviso") == hoy) return
        val texto = LicenciaRules.aviso(guardada, System.currentTimeMillis())
            ?: (if (completa) null else LicenciaRules.avisoGratis(gratisRestante)) ?: return
        Config.setStr("licenciaAviso", hoy)
        aviso = texto
    }

    /** Huella anónima del PC: sale del identificador de Windows, que no cambia al reinstalar la app. */
    private fun huella(): String? = runCatching {
        val p = ProcessBuilder("reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid", "/reg:64").redirectErrorStream(true).start()
        val texto = p.inputStream.bufferedReader().readText()
        val id = Regex("MachineGuid\\s+REG_SZ\\s+(\\S+)").find(texto)?.groupValues?.get(1) ?: return null
        java.security.MessageDigest.getInstance("SHA-256").digest("mm-iptv:gratis:$id".toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** Pregunta desde cuándo usa la app este PC. Sin internet sigue la cuenta que lleva la app. */
    private suspend fun revisarGratis() {
        val local = LicenciaRules.DIAS_GRATIS * LicenciaRules.DIA - gratisRestante
        val usado = withContext(Dispatchers.IO) {
            try {
                val h = huella() ?: return@withContext null
                val pedido = Request.Builder().url((System.getProperty("mm.licencias") ?: URL).replace("/v1/estado", "/v1/gratis"))
                    .post(JSONObject().put("huella", h).put("usado", local).toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())).build()
                Http.client.newCall(pedido).execute().use { r ->
                    if (!r.isSuccessful) null else JSONObject(r.body?.string().orEmpty()).optLong("usado", -1L).takeIf { it >= 0L }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } ?: return
        val ahora = System.currentTimeMillis()
        if (ahora >= LicenciaRules.RELOJ_MINIMO) Config.setStr("gratisDesde", "${LicenciaRules.inicioGratis(numero("gratisDesde"), usado, ahora)}")
        evaluar()
    }

    private suspend fun consultar(codigo: String): LicenciaGuardada? = withContext(Dispatchers.IO) {
        try {
            val cuerpo = JSONObject().put("codigo", codigo).put("equipo", Config.deviceId)
                .put("modelo", "PC con " + System.getProperty("os.name")).put("version", Config.version).toString()
            val pedido = Request.Builder().url(System.getProperty("mm.licencias") ?: URL)
                .post(cuerpo.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())).build()
            Http.client.newCall(pedido).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val j = JSONObject(r.body?.string().orEmpty())
                if (!j.has("estado")) return@withContext null
                LicenciaGuardada(
                    codigo, j.getString("estado"), j.optString("tipo"),
                    if (j.isNull("vence")) "" else j.optString("vence"), j.optInt("gracia"), System.currentTimeMillis(),
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun LicenciaPage(pedir: Boolean = false) {
    val scope = rememberCoroutineScope()
    var codigo by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    val l = Licencia.guardada
    val rojo = ButtonDefaults.buttonColors(containerColor = Brand.Red)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp).widthIn(max = 760.dp)) {
        Text("Licencia", color = Brand.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().background(Brand.Card, Brand.Shape).padding(18.dp)) {
            Text(LicenciaRules.describir(l, System.currentTimeMillis(), Licencia.gratisRestante), color = if (Licencia.completa || l == null) Brand.Text else Color(0xFFFF8A80), fontSize = 17.sp)
            if (pedir) Text("Tus listas siguen guardadas. Pide tu código a contacto@mme.cl", color = Brand.Muted)
            if (l != null) Text("Código ${LicenciaRules.bonito(l.codigo)}", color = Brand.Muted)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                codigo, { codigo = it.uppercase(); mensaje = null },
                label = { Text(if (l == null) "Código de licencia" else "Cambiar por otro código") }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Red, focusedLabelColor = Brand.Red, cursorColor = Brand.Red),
                modifier = Modifier.fillMaxWidth(),
            )
            mensaje?.let { Text(it, color = if (error) Color(0xFFFF8A80) else Brand.Green, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(enabled = !ocupado && LicenciaRules.normalizar(codigo).length == 12, colors = rojo, onClick = {
                    ocupado = true
                    scope.launch {
                        val fallo = Licencia.activar(codigo)
                        error = fallo != null
                        mensaje = fallo ?: "Listo. " + (Licencia.guardada?.let(LicenciaRules::titulo) ?: "Licencia activada") + "."
                        if (fallo == null) codigo = ""
                        ocupado = false
                    }
                }) { Text(if (ocupado) "Revisando…" else "Activar") }
                if (l != null) TextButton(enabled = !ocupado, onClick = {
                    ocupado = true
                    scope.launch {
                        val ok = Licencia.revisar()
                        error = !ok
                        mensaje = if (ok) "Licencia revisada." else "No se pudo revisar. Revisa tu internet."
                        ocupado = false
                    }
                }) { Text("Volver a revisar", color = Brand.Text) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().background(Brand.Card, Brand.Shape).padding(18.dp)) {
            Text("Versión gratis, ${LicenciaRules.DIAS_GRATIS} días", color = Brand.Text, fontWeight = FontWeight.Bold)
            Text("Una lista, canales en vivo, películas, series y búsqueda.", color = Brand.Muted)
            Spacer(Modifier.height(12.dp))
            Text("Versión de pago, con licencia", color = Brand.Text, fontWeight = FontWeight.Bold)
            Text("Sin el límite de ${LicenciaRules.DIAS_GRATIS} días. Varias listas, guía de TV, favoritos y perfiles.", color = Brand.Muted)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "La licencia es solo de la app: no incluye canales, películas ni listas. Al activar se envían el código, un ID de este equipo " +
                "(${Config.deviceId}), el sistema y la versión de la app. Para contar los días gratis se envía una huella anónima del PC.",
            color = Brand.Muted, fontSize = 13.sp,
        )
    }
}

@Composable
fun LicenciaAviso(onAbrir: () -> Unit) {
    val texto = Licencia.aviso ?: return
    AlertDialog(
        onDismissRequest = { Licencia.aviso = null },
        containerColor = Brand.Card,
        title = { Text("Licencia de MM IPTV", color = Brand.Text) },
        text = { Text(texto, color = Brand.Muted) },
        confirmButton = { TextButton(onClick = { Licencia.aviso = null; onAbrir() }) { Text("Ver licencia", color = Brand.Red) } },
        dismissButton = { TextButton(onClick = { Licencia.aviso = null }) { Text("Ahora no", color = Brand.Text) } },
    )
}
