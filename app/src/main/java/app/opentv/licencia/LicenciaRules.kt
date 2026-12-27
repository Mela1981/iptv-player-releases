/*
 * MM IPTV — reglas de la licencia del reproductor. GPL-3.0-or-later.
 * La misma lógica está en la app de Windows (desktop/.../Licencia.kt).
 */
package app.opentv.licencia

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Lo último que dijo el servicio de licencias sobre el código de este equipo. */
data class LicenciaGuardada(
    val codigo: String,
    /** activa, gracia, vencida, pausada, otro_equipo o no_existe. */
    val estado: String,
    val tipo: String,
    /** Fecha AAAA-MM-DD, o vacío si no vence. */
    val vence: String,
    /** Días extra que siguen al vencimiento. */
    val gracia: Int,
    val revisadaMillis: Long,
)

object LicenciaRules {
    const val DIA = 86_400_000L
    /** Días que la licencia sigue valiendo sin poder consultar el servicio. */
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

    private fun dia(millis: Long): Long =
        Math.floorDiv(millis + TimeZone.getDefault().getOffset(millis), DIA)

    /** Días que faltan: 0 = vence hoy, negativo = ya venció, null = no vence. */
    fun diasRestantes(vence: String, ahora: Long): Int? {
        if (vence.isBlank()) return null
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }
        val millis = runCatching { f.parse(vence)?.time }.getOrNull() ?: return null
        return (millis / DIA - dia(ahora)).toInt()
    }

    /** Si están disponibles las funciones completas. */
    fun completa(l: LicenciaGuardada?, ahora: Long): Boolean {
        if (l == null || (l.estado != "activa" && l.estado != "gracia")) return false
        val edad = ahora - l.revisadaMillis
        // Si el reloj quedó antes de la última consulta, se exige volver a consultar
        if (edad < -DIA || edad > DIAS_SIN_INTERNET * DIA) return false
        val dias = diasRestantes(l.vence, ahora) ?: return true
        return dias >= -l.gracia
    }

    /** Texto corto para la pantalla de licencia. */
    fun describir(l: LicenciaGuardada?, ahora: Long, gratis: Long): String {
        if (l == null) return if (gratis > 0L) "Versión gratis: te ${quedan(gratis)}."
            else "Tus $DIAS_GRATIS días gratis terminaron. Escribe tu código de licencia para seguir usando MM IPTV."
        val sigue = if (gratis > 0L) "Por ahora sigues con la versión gratis." else "Reactívala o escribe otro código para seguir usando MM IPTV."
        val fecha = l.vence.split("-").reversed().joinToString("-")
        val dias = diasRestantes(l.vence, ahora)
        return when {
            l.estado == "pausada" -> "Tu licencia está pausada. $sigue"
            l.estado == "otro_equipo" -> "Este código ya se usa en otro equipo. $sigue"
            l.estado == "no_existe" -> "Este código ya no es válido. $sigue"
            completa(l, ahora) && dias == null -> "${titulo(l)}. Licencia ${l.tipo.lowercase()}, no vence."
            completa(l, ahora) && dias != null && dias >= 0 -> "${titulo(l)}. Licencia ${l.tipo.lowercase()}, vence el $fecha."
            completa(l, ahora) -> "Tu licencia venció el $fecha. Renuévala pronto para seguir usando MM IPTV."
            dias != null && dias < 0 -> "Tu licencia venció el $fecha. $sigue"
            else -> "Hace más de $DIAS_SIN_INTERNET días que no se puede confirmar tu licencia. Conéctate a internet y toca Volver a revisar."
        }
    }

    /** Aviso al abrir la app: por vencer (7 días o menos), en días de gracia, o null. */
    fun aviso(l: LicenciaGuardada?, ahora: Long): String? {
        if (l == null) return null
        val dias = diasRestantes(l.vence, ahora) ?: return null
        if (!completa(l, ahora)) return null
        return when {
            dias > 7 -> null
            dias > 1 -> "Tu licencia de MM IPTV vence en $dias días. Renuévala para seguir usando la app."
            dias == 1 -> "Tu licencia de MM IPTV vence mañana. Renuévala para seguir usando la app."
            dias == 0 -> "Tu licencia de MM IPTV vence hoy. Renuévala para seguir usando la app."
            else -> "Tu licencia de MM IPTV venció. Tienes unos días más para renovarla antes de que la app pida licencia."
        }
    }
}
