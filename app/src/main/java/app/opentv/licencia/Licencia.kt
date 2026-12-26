/*
 * MM IPTV — licencia del reproductor. GPL-3.0-or-later.
 */
package app.opentv.licencia

import android.content.Context
import android.os.Build
import android.util.Log
import app.opentv.BuildConfig
import app.opentv.core.ServiceLocator
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * El código solo habilita las funciones completas de la app en este equipo. No trae listas,
 * servidores ni usuarios: cada persona agrega las suyas. Sin licencia, la app funciona 3 días en su
 * versión gratis y después pide un código. Las listas guardadas no se tocan.
 */
object Licencia {
    const val URL = "https://licencias.mme.cl/v1/estado"
    private const val URL_GRATIS = "https://licencias.mme.cl/v1/gratis"
    private const val PREFS = "mm_licencia"
    private const val PREFS_GRATIS = "mm_gratis"

    private val _guardada = MutableStateFlow<LicenciaGuardada?>(null)
    val guardada: StateFlow<LicenciaGuardada?> = _guardada.asStateFlow()
    private val _completa = MutableStateFlow(false)
    val completa: StateFlow<Boolean> = _completa.asStateFlow()

    /** true cuando no hay licencia vigente y se acabaron los días gratis: la app solo muestra la pantalla de licencia. */
    private val _bloqueada = MutableStateFlow(false)
    val bloqueada: StateFlow<Boolean> = _bloqueada.asStateFlow()

    /** Hay un canal o una película en pantalla. */
    @Volatile var viendo = false

    fun gratisRestante(context: Context): Long {
        val p = context.getSharedPreferences(PREFS_GRATIS, Context.MODE_PRIVATE)
        return LicenciaRules.gratisRestante(p.getLong("desde", 0L), p.getLong("visto", 0L), System.currentTimeMillis())
    }

    /** Avanza el plazo gratis y decide si hay que pedir la licencia. No interrumpe lo que se está viendo. */
    fun evaluar(context: Context) {
        val ahora = System.currentTimeMillis()
        val p = context.getSharedPreferences(PREFS_GRATIS, Context.MODE_PRIVATE)
        if (ahora >= LicenciaRules.RELOJ_MINIMO) {
            if (p.getLong("desde", 0L) == 0L) p.edit().putLong("desde", ahora).putLong("visto", ahora).apply()
            else if (ahora - p.getLong("visto", 0L) > 600_000L) p.edit().putLong("visto", ahora).apply()
        }
        _completa.value = LicenciaRules.completa(_guardada.value, ahora)
        val pedir = !_completa.value && gratisRestante(context) <= 0L
        if (!pedir || !viendo) _bloqueada.value = pedir
    }

    /** Función de la licencia que alguien quiso usar en la versión gratis. */
    private val _pedida = MutableStateFlow<String?>(null)
    val pedida: StateFlow<String?> = _pedida.asStateFlow()
    /** Aviso de vencimiento para mostrar una vez al día. */
    private val _aviso = MutableStateFlow<String?>(null)
    val aviso: StateFlow<String?> = _aviso.asStateFlow()

    /** Una línea para la lista de Ajustes. */
    fun resumen(context: Context): String =
        LicenciaRules.describir(_guardada.value, System.currentTimeMillis(), gratisRestante(context))

    fun cerrarAvisos() { _pedida.value = null; _aviso.value = null }

    /** true si se puede usar [funcion]; si no, muestra que es parte de la licencia. */
    fun permite(funcion: String): Boolean {
        if (_completa.value) return true
        _pedida.value = funcion
        return false
    }

    /** Carga lo guardado. Es rápido y se llama antes de dibujar la primera pantalla. */
    fun iniciar(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val codigo = p.getString("codigo", null)
        publicar(
            if (codigo.isNullOrBlank()) null else LicenciaGuardada(
                codigo, p.getString("estado", "").orEmpty(), p.getString("tipo", "").orEmpty(),
                p.getString("vence", "").orEmpty(), p.getInt("gracia", 0), p.getLong("revisada", 0L),
            ),
        )
        evaluar(context)
    }

    private fun publicar(l: LicenciaGuardada?) {
        _guardada.value = l
        _completa.value = LicenciaRules.completa(l, System.currentTimeMillis())
    }

    private fun guardar(context: Context, l: LicenciaGuardada?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (l == null) clear() else {
                putString("codigo", l.codigo); putString("estado", l.estado); putString("tipo", l.tipo)
                putString("vence", l.vence); putInt("gracia", l.gracia); putLong("revisada", l.revisadaMillis)
            }
        }.apply()
        publicar(l)
        evaluar(context)
    }

    /** Identificador propio de la app en este equipo; se crea una vez y no sale de ningún dato personal. */
    fun equipo(context: Context): String {
        // Mismo lugar que las versiones anteriores, para que el equipo conserve su ID
        val p = context.getSharedPreferences("mm_activation", Context.MODE_PRIVATE)
        p.getString("device_id", null)?.let { return it }
        val bytes = ByteArray(6).also { SecureRandom().nextBytes(it) }
        bytes[0] = 0x02
        val id = bytes.joinToString(":") { "%02X".format(it) }
        p.edit().putString("device_id", id).apply()
        return id
    }

    /** Escribe un código nuevo. Devuelve el mensaje de error, o null si quedó activo. */
    suspend fun activar(context: Context, texto: String): String? {
        val codigo = LicenciaRules.normalizar(texto)
        if (codigo.length != 12) return "El código tiene 12 letras y números. Revísalo."
        val r = consultar(context, codigo) ?: return "No se pudo revisar el código. Revisa tu internet e inténtalo de nuevo."
        return when (r.estado) {
            "activa", "gracia" -> { guardar(context, r); null }
            "vencida" -> "Ese código está vencido. Renuévalo y vuelve a escribirlo."
            "pausada" -> "Ese código está pausado."
            "otro_equipo" -> "Ese código ya se usa en otro equipo."
            else -> "Ese código no es válido. Revísalo."
        }
    }

    /** Consulta de nuevo el código guardado. Sin internet no cambia nada. Devuelve si hubo respuesta. */
    suspend fun revisar(context: Context, alAbrir: Boolean = false): Boolean {
        if (alAbrir && !_completa.value) revisarGratis(context)
        val actual = _guardada.value ?: run {
            if (alAbrir) avisar(context)
            return true
        }
        val r = consultar(context, actual.codigo)
        // Mientras se consultaba pudieron cambiar el código: esa respuesta ya no sirve
        if (_guardada.value?.codigo != actual.codigo) return true
        if (r != null) {
            // Si la respuesta no trae datos (pausada, otro equipo), se conserva lo que se sabía
            guardar(context, if (r.tipo.isBlank()) r.copy(tipo = actual.tipo, vence = actual.vence, gracia = actual.gracia) else r)
        } else {
            publicar(actual)
            evaluar(context)
        }
        if (alAbrir) avisar(context)
        return r != null
    }

    fun quitar(context: Context) = guardar(context, null)

    private fun avisar(context: Context) {
        val ahora = System.currentTimeMillis()
        val texto = LicenciaRules.aviso(_guardada.value, ahora)
            ?: (if (_completa.value) null else LicenciaRules.avisoGratis(gratisRestante(context))) ?: return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hoy = ahora / LicenciaRules.DIA
        if (p.getLong("aviso_dia", -1L) == hoy) return
        p.edit().putLong("aviso_dia", hoy).apply()
        _aviso.value = texto
    }

    /**
     * Huella anónima del equipo: no cambia al reinstalar la app y no permite saber quién es la persona.
     * null en los equipos que no entregan un identificador propio.
     */
    @android.annotation.SuppressLint("HardwareIds")
    private fun huella(context: Context): String? {
        val id = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
        // El segundo es un valor repetido en muchos equipos por una falla conocida de Android
        if (id.isNullOrBlank() || id == "9774d56d682e549c" || id.all { it == '0' }) return null
        return java.security.MessageDigest.getInstance("SHA-256").digest("mm-iptv:gratis:$id".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    /** Pregunta desde cuándo usa la app este equipo. Sin internet sigue la cuenta que lleva la app. */
    private suspend fun revisarGratis(context: Context) {
        val huella = huella(context) ?: return
        val p = context.getSharedPreferences(PREFS_GRATIS, Context.MODE_PRIVATE)
        val local = LicenciaRules.DIAS_GRATIS * LicenciaRules.DIA - gratisRestante(context)
        val usado = withContext(Dispatchers.IO) {
            try {
                val cuerpo = buildJsonObject { put("huella", JsonPrimitive(huella)); put("usado", JsonPrimitive(local)) }.toString()
                val pedido = Request.Builder().url(URL_GRATIS)
                    .post(cuerpo.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())).build()
                ServiceLocator.get(context).httpClient.newCall(pedido).execute().use { r ->
                    if (!r.isSuccessful) null
                    else Json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject["usado"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        } ?: return
        val ahora = System.currentTimeMillis()
        if (ahora >= LicenciaRules.RELOJ_MINIMO) {
            p.edit().putLong("desde", LicenciaRules.inicioGratis(p.getLong("desde", 0L), usado, ahora)).apply()
        }
        evaluar(context)
    }

    private suspend fun consultar(context: Context, codigo: String): LicenciaGuardada? = withContext(Dispatchers.IO) {
        try {
            val cuerpo = buildJsonObject {
                put("codigo", JsonPrimitive(codigo))
                put("equipo", JsonPrimitive(equipo(context)))
                put("modelo", JsonPrimitive((Build.MANUFACTURER + " " + Build.MODEL).trim()))
                put("version", JsonPrimitive(BuildConfig.VERSION_NAME))
            }.toString()
            val pedido = Request.Builder().url(URL)
                .post(cuerpo.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())).build()
            ServiceLocator.get(context).httpClient.newCall(pedido).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val j = Json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject
                val estado = j["estado"]?.jsonPrimitive?.contentOrNull ?: return@withContext null
                LicenciaGuardada(
                    codigo, estado, j["tipo"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    j["vence"]?.jsonPrimitive?.contentOrNull.orEmpty(), j["gracia"]?.jsonPrimitive?.intOrNull ?: 0,
                    System.currentTimeMillis(),
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i("Licencia", "Sin respuesta: ${e.message}")
            null
        }
    }
}
