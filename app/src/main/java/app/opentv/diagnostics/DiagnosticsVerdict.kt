/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.diagnostics

import java.util.Locale

enum class Severity { GOOD, INFO, WARN, BAD }

/** One plain-language conclusion drawn from the measurements, with what to do about it. */
data class Finding(val severity: Severity, val title: String, val detail: String)

/**
 * Turns the raw measurements into answers to the only question a viewer has: *why is it buffering,
 * and whose fault is it?*
 *
 * Everything here is a pure function of recorded sessions and test results, so the reasoning can be
 * unit-tested and never depends on the state of the network at the moment the screen is opened.
 * The rules are deliberately conservative: a finding only blames something when the numbers
 * separate it from the alternatives, because "it's your Wi-Fi" said wrongly sends people off to buy
 * routers they do not need.
 */
object DiagnosticsVerdict {

    fun mbps(bps: Long): String = when {
        bps < 50_000 -> "–"
        bps < 10_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
        else -> String.format(Locale.US, "%d Mbps", bps / 1_000_000)
    }

    /**
     * @param sessions recent viewing, newest first
     * @param probes recent test results, newest first
     * @param sourceNames provider display names by source id
     */
    fun findings(
        sessions: List<StreamSession>,
        probes: List<ProbeResult>,
        sourceNames: Map<Long, String>,
    ): List<Finding> {
        val out = ArrayList<Finding>()
        fun nameOf(sourceId: Long) = sourceNames[sourceId] ?: "este proveedor"

        // ---- The internet connection itself ------------------------------------------------
        val internet = probes.firstOrNull { it.kind == ProbeResult.KIND_INTERNET }
        var internetHealthy = false
        if (internet != null) {
            when {
                !internet.ok -> out += Finding(
                    Severity.BAD, "Este equipo no tiene internet",
                    "La prueba de velocidad falló: ${internet.error ?: "sin respuesta"}. Sin internet no se verá nada: " +
                        "revisa el cable de red o el wifi de este equipo.",
                )
                internet.throughputBps < SLOW_INTERNET_BPS -> out += Finding(
                    Severity.BAD, "Tu internet está lento (${mbps(internet.throughputBps)})",
                    "Los canales HD necesitan 8 Mbps estables y los 4K cerca de 25. A esta velocidad es normal que se corte, " +
                        "sea cual sea el proveedor. Las versiones de menor calidad de un canal se verán mejor.",
                )
                internet.throughputBps < MODEST_INTERNET_BPS -> out += Finding(
                    Severity.WARN, "Tu internet alcanza para HD y queda justo para 4K (${mbps(internet.throughputBps)})",
                    "El HD debería verse bien. El 4K necesita unos 25 Mbps solo para él, así que puede cortarse cuando " +
                        "alguien más en la casa usa la conexión.",
                )
                else -> internetHealthy = true
            }
            if (internet.ok && (internet.jitterMillis > HIGH_JITTER_MILLIS || internet.latencyMillis > HIGH_LATENCY_MILLIS)) {
                internetHealthy = false
                val wifi = internet.transport == "wifi"
                out += Finding(
                    Severity.WARN,
                    "La conexión está inestable (${internet.latencyMillis} ms, ±${internet.jitterMillis} ms)",
                    if (wifi) {
                        "Los tiempos de respuesta varían mucho, y con wifi eso suele ser señal débil o muchas redes cerca. La TV " +
                            "en vivo lo nota enseguida. Se arregla con un cable de red a este equipo, o acercándolo al " +
                            "router."
                    } else {
                        "Los tiempos de respuesta varían mucho aunque este equipo no usa wifi. Puede ser la " +
                            "línea misma u otro equipo de la casa que la está ocupando."
                    },
                )
            }
        }

        // ---- Each provider's record --------------------------------------------------------
        val byProvider = sessions.filter { it.sourceId != 0L }.groupBy { it.sourceId }
            .mapValues { HealthSummary.of(it.value) }
            .filterValues { it.confident }
        val poor = byProvider.filterValues { gradeOf(it.score()) == HealthGrade.POOR }
        val good = byProvider.filterValues { gradeOf(it.score()) == HealthGrade.GOOD }
        for ((sourceId, summary) in poor) {
            // Counts, not hourly rates: a rate worked out from a few minutes of viewing reads as
            // far worse (or better) than what the viewer actually sat through.
            val minutes = (summary.watchedMillis / 60_000).coerceAtLeast(1)
            val record = buildString {
                append("se detuvo a cargar ${summary.stallCount} ${if (summary.stallCount == 1) "vez" else "veces"}")
                append(" (${summary.stallMillis / 1000} s de espera)")
                if (summary.reconnects > 0) append(", cortó la conexión ${summary.reconnects} ${if (summary.reconnects == 1) "vez" else "veces"}")
                if (summary.failedStarts > 0) append(" y ${summary.failedStarts} ${if (summary.failedStarts == 1) "canal nunca abrió" else "canales nunca abrieron"}")
                append(" en $minutes ${if (minutes == 1L) "minuto" else "minutos"} de uso")
            }
            val detail = when {
                good.isNotEmpty() ->
                    "En el mismo período, ${nameOf(good.keys.first())} se vio bien en este mismo equipo y " +
                        "red, así que el problema es de ${nameOf(sourceId)}: un servidor sobrecargado o una mala " +
                        "ruta hacia él. No se arregla desde tu casa."
                internetHealthy ->
                    "Tu internet salió bien en la prueba (${mbps(internet!!.throughputBps)}), así que el problema está entre " +
                        "tu compañía y el servidor del proveedor, o en ese servidor. Prueba otra versión del " +
                        "canal, o usa la comparación con VPN de más abajo para ver si otra ruta ayuda."
                else ->
                    "Haz la prueba de velocidad de más abajo para saber si es el proveedor o tu conexión."
            }
            out += Finding(Severity.BAD, "${nameOf(sourceId)} se está cortando", "Con ${nameOf(sourceId)}: $record. $detail")
        }

        // ---- "It plays, then jumps back a few seconds" -------------------------------------
        val reconnects = sessions.sumOf { it.reconnects }
        val jumps = sessions.sumOf { it.backwardJumps }
        if (reconnects >= MIN_RECONNECTS_TO_REPORT) {
            val worstHost = sessions.filter { it.reconnects > 0 }.groupBy { it.host }
                .maxByOrNull { e -> e.value.sumOf { it.reconnects } }?.key.orEmpty()
            out += Finding(
                Severity.WARN,
                "La imagen retrocede unos segundos: encontramos la causa",
                "El servidor del proveedor cortó la señal a mitad de programa $reconnects veces hace poco" +
                    (if (worstHost.isNotEmpty()) " (casi siempre $worstHost)" else "") +
                    ". Cada vez la app se reconecta sola en uno o dos segundos, y el servidor empieza la " +
                    "conexión nueva un poco antes de donde iba, por eso ves otra vez los últimos segundos" +
                    (if (jumps > 0) " (medimos $jumps repeticiones)" else "") +
                    ". Es el proveedor el que corta, casi siempre porque su servidor está sobrecargado o porque la " +
                    "cuenta se usa en otro equipo.",
            )
        }

        // ---- Stream tests ------------------------------------------------------------------
        val streamProbes = probes.filter { it.kind == ProbeResult.KIND_STREAM }.distinctBy { it.channelId to it.vpn }
        for (p in streamProbes.filter { it.ok && it.bitrateBps > 0 && it.throughputBps > 0 }.take(3)) {
            val headroom = p.throughputBps.toDouble() / p.bitrateBps
            if (headroom < MIN_HEADROOM) {
                val blame = if (internetHealthy && internet!!.throughputBps > p.throughputBps * 3) {
                    "Tu internet llegó a ${mbps(internet.throughputBps)} en la misma prueba, así que es el servidor " +
                        "del proveedor el que no manda la señal a tiempo."
                } else {
                    "No hay margen: cualquier baja se nota como un corte."
                }
                out += Finding(
                    Severity.BAD,
                    "${p.label} llega muy lento para verse bien",
                    "La señal necesita ${mbps(p.bitrateBps)} y ${p.host} entregó ${mbps(p.throughputBps)}. $blame",
                )
            }
        }

        // ---- Provider servers --------------------------------------------------------------
        val portals = probes.filter { it.kind == ProbeResult.KIND_PORTAL }.distinctBy { it.sourceId to it.vpn }
        for (p in portals.filter { !it.vpn }.ifEmpty { portals }) {
            when {
                !p.ok -> out += Finding(
                    Severity.BAD, "El servidor de ${p.label} no respondió",
                    "${p.error ?: "Sin respuesta"}. Si los canales de este proveedor no abren, es por esto.",
                )
                p.dnsMillis > SLOW_DNS_MILLIS -> out += Finding(
                    Severity.WARN, "Encontrar la dirección de ${p.label} es lento (${p.dnsMillis} ms)",
                    "Esa demora se suma a cada cambio de canal. Poner el DNS de este equipo o del router en " +
                        "1.1.1.1 u 8.8.8.8 suele quitarla.",
                )
                p.ttfbMillis > SLOW_TTFB_MILLIS -> out += Finding(
                    Severity.WARN, "El servidor de ${p.label} responde lento (${p.ttfbMillis} ms)",
                    "Un servidor sano responde en menos de medio segundo. Si tarda, los canales demoran en abrir, " +
                        "y es señal de que está ocupado.",
                )
            }
        }

        // ---- Damaged at source ---------------------------------------------------------------
        val gaps = sessions.sumOf { it.streamGaps }
        val gapHours = sessions.sumOf { it.watchedMillis } / 3_600_000.0
        if (gaps >= MIN_STREAM_GAPS && gapHours > 0 && gaps / gapHours >= STREAM_GAPS_PER_HOUR) {
            val worst = sessions.filter { it.streamGaps > 0 }.groupBy { it.channelName }
                .maxByOrNull { (_, list) -> list.sumOf { it.streamGaps } }?.key.orEmpty()
            out += Finding(
                Severity.WARN, "La señal llega con partes perdidas",
                "El sonido saltó $gaps veces porque una parte de la señal nunca llegó" +
                    (if (worst.isNotEmpty()) ", sobre todo en $worst" else "") + ". La señal ya viene dañada " +
                    "desde el proveedor: no se arregla con más velocidad ni con una VPN, sino con otra copia " +
                    "del canal o con otro proveedor.",
            )
        }

        // ---- Does a VPN help? --------------------------------------------------------------
        vpnFinding(sessions, probes)?.let { out += it }

        // ---- The box itself ----------------------------------------------------------------
        val watchedMinutes = sessions.sumOf { it.watchedMillis } / 60_000.0
        val dropped = sessions.sumOf { it.droppedFrames }
        if (watchedMinutes >= 10 && dropped / watchedMinutes > DROPPED_FRAMES_PER_MINUTE) {
            out += Finding(
                Severity.WARN, "A este equipo le cuesta mostrar el video",
                "Se saltó $dropped cuadros en los últimos ${watchedMinutes.toInt()} minutos. Se ve como " +
                    "tirones, no como cortes, y es del equipo, no de la red. Una versión de menor calidad " +
                    "del canal (HD en vez de 4K, o 25 cuadros en vez de 50) se verá fluida.",
            )
        }

        if (out.isEmpty()) {
            out += if (internet == null && byProvider.isEmpty()) {
                Finding(
                    Severity.INFO, "Aún no hay mediciones",
                    "Haz la prueba de velocidad o simplemente mira TV: cada canal que ves se mide " +
                        "solo, y los resultados aparecen aquí.",
                )
            } else {
                Finding(
                    Severity.GOOD, "Todo lo medido se ve bien",
                    "No hay señales de problemas en tu conexión ni en tus proveedores.",
                )
            }
        }
        return out.sortedByDescending { it.severity.ordinal }
    }

    /**
     * Compares like with like — the same provider watched with and without a VPN — and only speaks
     * when both sides have enough viewing behind them to mean something.
     */
    private fun vpnFinding(sessions: List<StreamSession>, probes: List<ProbeResult>): Finding? {
        val on = HealthSummary.of(sessions.filter { it.vpn })
        val off = HealthSummary.of(sessions.filter { !it.vpn })
        if (on.confident && off.confident) {
            val delta = on.score() - off.score()
            if (delta >= VPN_SCORE_DELTA) {
                return Finding(
                    Severity.INFO, "Los canales se ven mejor con la VPN encendida",
                    "Con la VPN sacó ${on.score()}/100 y sin ella ${off.score()}/100. Cuando una VPN " +
                        "mejora las cosas, suele ser porque tu compañía de internet frena o encamina mal " +
                        "este tipo de tráfico. Conviene dejarla encendida para ver TV.",
                )
            }
            if (delta <= -VPN_SCORE_DELTA) {
                return Finding(
                    Severity.INFO, "Tu VPN empeora la señal",
                    "Con la VPN sacó ${on.score()}/100 y sin ella ${off.score()}/100. El servidor " +
                        "de la VPN está lejos o congestionado. Prueba una ubicación más cercana, o " +
                        "apágala para ver TV.",
                )
            }
        }
        // No viewing on both sides yet: fall back to comparing the same stream test either way.
        val tests = probes.filter { it.kind == ProbeResult.KIND_STREAM && it.ok && it.throughputBps > 0 }
        for (withVpn in tests.filter { it.vpn }) {
            val without = tests.firstOrNull { !it.vpn && it.channelId == withVpn.channelId } ?: continue
            val ratio = withVpn.throughputBps.toDouble() / without.throughputBps
            // Server-paced streams arrive at the stream's own bitrate either way; only a clear gap
            // says anything.
            if (ratio >= VPN_SPEED_RATIO) {
                return Finding(
                    Severity.INFO, "Con VPN se llega más rápido a ${withVpn.host}",
                    "${withVpn.label} llegó a ${mbps(withVpn.throughputBps)} con la VPN y a " +
                        "${mbps(without.throughputBps)} sin ella. Parece que tu compañía de internet limita este " +
                        "tráfico; conviene dejar la VPN encendida para ver TV.",
                )
            }
            if (ratio <= 1 / VPN_SPEED_RATIO) {
                return Finding(
                    Severity.INFO, "Con VPN se llega más lento a ${withVpn.host}",
                    "${withVpn.label} llegó a ${mbps(withVpn.throughputBps)} con la VPN y a " +
                        "${mbps(without.throughputBps)} sin ella. Aquí la VPN te quita velocidad.",
                )
            }
        }
        return null
    }

    private const val SLOW_INTERNET_BPS = 10_000_000L
    private const val MODEST_INTERNET_BPS = 25_000_000L
    private const val HIGH_JITTER_MILLIS = 30L
    private const val HIGH_LATENCY_MILLIS = 150L
    private const val MIN_RECONNECTS_TO_REPORT = 3
    private const val MIN_HEADROOM = 1.3
    private const val SLOW_DNS_MILLIS = 400L
    private const val SLOW_TTFB_MILLIS = 1_500L
    private const val DROPPED_FRAMES_PER_MINUTE = 30.0
    private const val MIN_STREAM_GAPS = 5
    private const val STREAM_GAPS_PER_HOUR = 6.0
    private const val VPN_SCORE_DELTA = 12
    private const val VPN_SPEED_RATIO = 1.4
}
