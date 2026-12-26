/*
 * MM IPTV — país donde está el equipo. GPL-3.0-or-later (basado en OpenTV).
 */
package app.opentv.core

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale
import java.util.TimeZone

/**
 * El idioma no dice dónde está el equipo: un celular en "Español (España)" o "Español (Estados
 * Unidos)" puede estar en Chile. Por eso primero la red móvil y la zona horaria, y el idioma al final.
 * No usa la ubicación ni pide permisos.
 */
object DeviceCountry {

    fun candidates(context: Context): List<String> {
        val phone = runCatching { context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager }.getOrNull()
        return from(
            network = runCatching { phone?.networkCountryIso }.getOrNull(),
            sim = runCatching { phone?.simCountryIso }.getOrNull(),
            timeZone = TimeZone.getDefault().id,
            locale = Locale.getDefault().country,
        )
    }

    internal fun from(network: String?, sim: String?, timeZone: String?, locale: String?): List<String> =
        listOf(network, ZONES[timeZone], sim, locale)
            .mapNotNull { it?.trim()?.uppercase(Locale.ROOT)?.takeIf { c -> c.length == 2 } }
            .distinct()

    private val ZONES = mapOf(
        "America/Santiago" to "CL", "America/Punta_Arenas" to "CL", "America/Coyhaique" to "CL",
        "Pacific/Easter" to "CL", "Chile/Continental" to "CL", "Chile/EasterIsland" to "CL",
        "America/Buenos_Aires" to "AR", "America/Argentina/Buenos_Aires" to "AR",
        "America/Argentina/Cordoba" to "AR", "America/Argentina/Mendoza" to "AR",
        "America/Mexico_City" to "MX", "America/Monterrey" to "MX", "America/Tijuana" to "MX",
        "America/Bogota" to "CO", "America/Lima" to "PE",
        "Europe/Madrid" to "ES", "Atlantic/Canary" to "ES",
    )
}
