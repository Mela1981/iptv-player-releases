/*
 * This file is part of MM IPTV, based on OpenTV.
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.pairing

import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind

/** Convierte lo que llegó del celular en un proveedor listo para probar. Funciones puras. */
object PairingForm {

    fun borrador(form: Map<String, String>): Source? {
        val pega = form["pega"].orEmpty().trim()
        val url = form["url"].orEmpty().trim()
        val usuario = form["username"].orEmpty().trim()
        val clave = form["password"].orEmpty().trim()
        val datos = when {
            pega.isNotEmpty() -> PegarLista.leer(pega)
            url.isEmpty() -> null
            form["kind"] == "m3u" -> PegarLista.Datos(PegarLista.Tipo.M3U, url)
            usuario.isNotEmpty() && clave.isNotEmpty() -> PegarLista.Datos(PegarLista.Tipo.XTREAM, url, usuario, clave)
            // El enlace completo pegado en la casilla del servidor también sirve.
            else -> PegarLista.leer(url)?.takeIf { it.tipo == PegarLista.Tipo.XTREAM }
        } ?: return null
        val kind = when (datos.tipo) {
            PegarLista.Tipo.XTREAM -> SourceKind.XTREAM
            PegarLista.Tipo.M3U -> SourceKind.M3U
            PegarLista.Tipo.STALKER -> SourceKind.STALKER
        }
        return Source(
            name = form["name"].orEmpty().trim().ifBlank { "Mi lista" },
            kind = kind,
            url = datos.url,
            username = datos.usuario.takeIf { it.isNotEmpty() },
            password = datos.clave.takeIf { it.isNotEmpty() },
            macAddress = datos.mac.takeIf { it.isNotEmpty() },
            epgUrl = form["epg"].orEmpty().trim().ifEmpty { datos.guia }.takeIf { it.isNotEmpty() },
        )
    }

    fun falta(form: Map<String, String>): String {
        val pega = form["pega"].orEmpty().trim()
        return when {
            pega.startsWith("#EXTM3U") -> "Pegaste el contenido de la lista. Pega el enlace, el que empieza con http."
            pega.isNotEmpty() -> "No encontramos todos los datos en el texto. Tiene que incluir el enlace completo, o el servidor, el usuario y la contraseña."
            form["url"].orEmpty().isBlank() -> "Pega el enlace o el mensaje de tu proveedor."
            else -> "Falta el usuario o la contraseña."
        }
    }

    /** Solo el nombre del servidor: nunca se muestra el usuario ni la clave. */
    fun servidor(url: String): String =
        url.substringAfter("://").substringBefore('/').substringAfterLast('@').substringBefore(':')
}
