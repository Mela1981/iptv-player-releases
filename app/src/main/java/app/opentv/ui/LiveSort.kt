/*
 * MM IPTV — orden de los canales de TV en vivo.
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.ui

import app.opentv.R
import java.text.Normalizer

/** Cómo se ordenan los canales de la guía de TV en vivo. */
enum class LiveChannelSort(val labelRes: Int) {
    PROVIDER(R.string.live_sort_provider),
    NAME(R.string.live_sort_name),
    NAME_DESC(R.string.live_sort_name_desc);

    /** El siguiente orden al pulsar el botón; al llegar al último vuelve al primero. */
    fun next(): LiveChannelSort = entries[(ordinal + 1) % entries.size]
}

private val MARKS = Regex("\\p{M}+")

/**
 * Clave de orden de un nombre: sin tildes, sin mayúsculas y sin los símbolos del principio
 * (`★`, `|`, `#`, comillas, espacios). Así "Ánimo" queda con la A y "| ESPN" con la E.
 */
internal fun liveSortKey(name: String): String =
    Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace(MARKS, "")
        .lowercase()
        .trimStart { !it.isLetterOrDigit() }

/** Compara dos claves leyendo los números como números: "canal 2" va antes que "canal 10". */
internal object NaturalKeyComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        // Los nombres sin letras ni números (clave vacía) van al final
        if (a.isEmpty() || b.isEmpty()) return b.length.coerceAtMost(1) - a.length.coerceAtMost(1)
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ie = i
                while (ie < a.length && a[ie].isDigit()) ie++
                var je = j
                while (je < b.length && b[je].isDigit()) je++
                val na = a.substring(i, ie).trimStart('0')
                val nb = b.substring(j, je).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
                i = ie
                j = je
            } else {
                if (ca != cb) return ca.compareTo(cb)
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}

/**
 * Ordena por el nombre que ve el usuario ([name]): con [LiveChannelSort.PROVIDER] deja el orden de
 * la lista tal cual. El orden es estable: nombres iguales conservan el orden del proveedor. La
 * clave de cada elemento se calcula una sola vez, porque una lista grande tiene decenas de miles.
 */
internal fun <T> sortByShownName(items: List<T>, sort: LiveChannelSort, name: (T) -> String): List<T> {
    if (sort == LiveChannelSort.PROVIDER || items.size < 2) return items
    val keyed = items.map { it to liveSortKey(name(it)) }
    val cmp = compareBy<Pair<T, String>, String>(NaturalKeyComparator) { it.second }
    return keyed.sortedWith(if (sort == LiveChannelSort.NAME) cmp else cmp.reversed()).map { it.first }
}
