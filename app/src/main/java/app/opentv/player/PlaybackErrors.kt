/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Turns a [PlaybackException] into something a person can act on.
 *
 * "ERROR_CODE_IO_BAD_HTTP_STATUS" tells a user nothing. Worse, the habit of showing a raw
 * error code on screen is what led one player to *remove* its 403 display entirely as a
 * "fix" — hiding the symptom while the stream still failed. The right answer is to say what
 * probably went wrong and what to try.
 */
@OptIn(UnstableApi::class)
object PlaybackErrors {

    // MM IPTV: cada mensaje parte diciendo de quién es la falla
    private const val CANAL = "Falla del canal (origen). "
    private const val EQUIPO = "Falla de este equipo, no del canal. "
    private const val CONEXION = "Falla de conexión. "

    /** @param format el video que traía el canal, si alcanzó a conocerse, por ejemplo "HEVC 3840x2160". */
    fun describe(error: PlaybackException, format: String? = null): String {
        val cause = error.cause
        if (cause is IOException) describeIo(cause)?.let { return it }
        val video = if (format == null) "" else " ($format)"

        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                CONEXION + "Se perdió la conexión con el servidor."

            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                CANAL + "El servidor respondió, pero lo que envía no es una señal de video."

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
                CANAL + "La señal llega dañada."

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                EQUIPO + "La señal llega bien, pero este equipo no puede con ese formato de video$video. " +
                    "Prueba el mismo canal en otra calidad o en otro equipo."

            PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "La señal llega, pero no se pudo mostrar$video. Si pasa solo en este canal, la señal viene dañada; " +
                    "si pasa en varios de la misma calidad, es este equipo."

            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
            PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED,
            PlaybackException.ERROR_CODE_DRM_UNSPECIFIED ->
                CANAL + "El canal viene protegido y no hay permiso para verlo."

            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ->
                "La señal quedó atrasada. Volviendo al vivo."

            else -> "No se pudo reproducir (${error.errorCodeName})."
        }
    }

    /** Lo que se sabe cuando el canal no arrancó a tiempo y el reproductor no dio un error propio. */
    fun describeStartup(lastLoadError: IOException?, receivedBytes: Long, format: String?): String = when {
        format != null ->
            EQUIPO + "La señal llega ($format), pero este equipo no alcanza a mostrarla. " +
                "Prueba el mismo canal en otra calidad o en otro equipo."
        lastLoadError != null -> describeIo(lastLoadError) ?: (CANAL + "La conexión con el canal se corta antes de mostrar imagen.")
        receivedBytes <= 0L -> CANAL + "El servidor no envía ninguna señal: el canal está fuera del aire."
        else -> CANAL + "Llegan datos, pero sin una imagen que se pueda leer: la señal viene dañada o protegida."
    }

    private fun describeIo(error: IOException): String? {
        var e: Throwable? = error
        while (e != null) {
            when (e) {
                is HttpDataSource.InvalidResponseCodeException -> return describeHttpStatus(e.responseCode)
                is UnknownHostException -> return CONEXION + "No se encuentra el servidor. Revisa tu internet y la dirección de tu lista."
                is SocketTimeoutException -> return CANAL + "El servidor no responde. Puede estar sobrecargado o caído."
                is ConnectException -> return CANAL + "El servidor rechaza la conexión. Puede estar caído."
            }
            e = e.cause
        }
        return null
    }

    fun describeHttpStatus(code: Int): String = when (code) {
        401 -> CANAL + "El servidor no acepta el usuario o la contraseña de tu lista (401)."
        403 -> CANAL + "El servidor no autoriza este canal (403). Puede que la cuenta ya esté en uso en otro equipo " +
            "o que tu lista no lo incluya."
        404, 410 -> CANAL + "El canal ya no existe en el servidor ($code). Actualiza tu lista."
        405 -> CANAL + "El servidor rechaza la dirección del canal (405)."
        429 -> CANAL + "El servidor limita las conexiones (429). Espera un momento."
        451 -> CANAL + "El servidor lo bloquea en esta región (451)."
        in 500..599 -> CANAL + "El servidor tiene problemas con este canal ($code)."
        else -> CANAL + "El servidor respondió con el código $code."
    }

    /** "HEVC 3840x2160", o null si no se sabe. */
    fun formatName(mimeType: String?, width: Int, height: Int): String? {
        val codec = when (mimeType) {
            null -> return null
            "video/hevc" -> "HEVC"
            "video/avc" -> "H.264"
            "video/mpeg2" -> "MPEG-2"
            "video/av01" -> "AV1"
            "video/dolby-vision" -> "Dolby Vision"
            else -> mimeType.substringAfter('/').uppercase()
        }
        return if (width > 0 && height > 0) "$codec ${width}x$height" else codec
    }
}
