package app.opentv

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Category
import app.opentv.data.model.Channel
import app.opentv.data.model.Movie
import app.opentv.data.model.Programme
import app.opentv.data.model.Series
import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind
import app.opentv.data.model.StreamKind
import app.opentv.licencia.Licencia
import app.opentv.ui.MainScreen
import app.opentv.ui.settings.LicenciaScreen
import app.opentv.ui.theme.OpenTvTheme
import coil.Coil
import coil.ImageLoader
import java.io.File
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dibuja la pantalla principal con títulos inventados y la guarda como imagen (solo si existe CAPTURAS). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePreviewTest {

    private val out = System.getenv("CAPTURAS")?.let(::File)

    @Test
    @Config(application = Application::class, sdk = [33], qualifiers = "es-w960dp-h540dp-land-television-xhdpi-notouch")
    fun tv() = capture("tv", television = true, keys = listOf(
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN,
    ))

    @Test
    @Config(application = Application::class, sdk = [33], qualifiers = "es-w411dp-h891dp-port-xhdpi")
    fun celular() = capture("celular", television = false, keys = emptyList())

    @Test
    @Config(application = Application::class, sdk = [33], qualifiers = "es-w960dp-h540dp-land-television-xhdpi-notouch")
    fun licenciaTv() = captureLicencia("licencia-tv")

    @Test
    @Config(application = Application::class, sdk = [33], qualifiers = "es-w411dp-h891dp-port-xhdpi")
    fun licenciaCelular() = captureLicencia("licencia-celular")

    /** La pantalla de licencia sin código y con una licencia vigente, y el aviso de función con licencia. */
    private fun captureLicencia(name: String) {
        assumeTrue(out != null)
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("mm_licencia", Application.MODE_PRIVATE)
        prefs.edit().clear().commit()
        Licencia.iniciar(app)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible().get()
        activity.setContent { OpenTvTheme(darkTheme = true) { Surface(Modifier.fillMaxSize()) { LicenciaScreen(onBack = {}) } } }
        settle(20)
        save(activity, "$name-basica")
        check(!Licencia.permite("Favoritos"))
        check(!Licencia.bloqueada.value)
        val gratis = app.getSharedPreferences("mm_gratis", Application.MODE_PRIVATE)
        gratis.edit().putLong("desde", System.currentTimeMillis() - 4 * 86_400_000L).commit()
        Licencia.evaluar(app)
        check(Licencia.bloqueada.value)
        activity.setContent { OpenTvTheme(darkTheme = true) { Surface(Modifier.fillMaxSize()) { LicenciaScreen(onBack = null) } } }
        settle(20)
        save(activity, "$name-pide")
        prefs.edit().putString("codigo", "ABCDEFGH2345").putString("estado", "activa").putString("tipo", "Mensual")
            .putString("vence", java.time.LocalDate.now().plusDays(20).toString()).putInt("gracia", 3)
            .putLong("revisada", System.currentTimeMillis()).commit()
        Licencia.cerrarAvisos()
        Licencia.iniciar(app)
        check(Licencia.permite("Favoritos"))
        check(!Licencia.bloqueada.value)
        settle(20)
        save(activity, "$name-activa")
    }

    private fun capture(name: String, television: Boolean, keys: List<Int>) {
        assumeTrue(out != null)
        val app = RuntimeEnvironment.getApplication()
        Coil.setImageLoader(ImageLoader.Builder(app).allowHardware(false).dispatcher(Dispatchers.IO).build())
        val graph = ServiceLocator.get(app)
        runBlocking(Dispatchers.IO) {
            val source = graph.database.sources().insert(Source(name = "Prueba", kind = SourceKind.XTREAM, url = "http://localhost"))
            graph.database.movies().upsertAll(MOVIES.mapIndexed { i, t ->
                Movie(sourceId = source, streamId = "$i", name = t, categoryId = "1", posterUrl = art(app, "pm$i", i * 37f, 400, 600),
                    rating = 5.5 + i % 5, year = 2026, plot = "", durationSeconds = 6000, containerExtension = "mp4",
                    streamUrl = "http://localhost/m$i", addedMillis = 1000L - i,
                    backdropUrl = if (i == 1) null else art(app, "bm$i", i * 37f, 1280, 720), genre = "Acción, Aventura")
            })
            graph.database.series().upsertAll(SERIES.mapIndexed { i, t ->
                Series(sourceId = source, seriesId = "$i", name = t, categoryId = "1", posterUrl = art(app, "ps$i", 180 + i * 41f, 400, 600),
                    rating = 6.0 + i % 4, year = 2026, plot = "", addedMillis = 1000L - i,
                    backdropUrl = art(app, "bs$i", 180 + i * 41f, 1280, 720), genre = "Drama, Misterio")
            })
        }
        val now = System.currentTimeMillis()
        runBlocking(Dispatchers.IO) {
            val source = graph.database.sources().enabled().first().id
            graph.database.categories().upsertAll(listOf(Category("cl", source, "CHILE HD", StreamKind.LIVE)))
            graph.database.channels().upsertAll(CHANNELS.mapIndexed { i, c ->
                Channel(sourceId = source, streamId = "$i", name = c.first, groupKey = c.first.lowercase().replace(" ", ""), categoryId = "cl",
                    logoUrl = null, epgChannelId = "g$i", number = i + 1, streamUrl = "http://localhost/c$i")
            })
            graph.database.programmes().upsertAll(CHANNELS.mapIndexedNotNull { i, c ->
                c.second?.let { Programme(feedId = 1, epgChannelId = "g$i", startUtcMillis = now - (10 + i * 9) * 60_000L, endUtcMillis = now + (12 + i * 7) * 60_000L, title = it) }
            })
        }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible().get()
        activity.setContent {
            OpenTvTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    MainScreen(
                        isCurrentDestination = true, isTelevision = television, hasSources = false, isSyncing = false,
                        onPlayChannel = {}, onOpenMovie = {}, onOpenSeries = {}, onResume = { _, _, _ -> }, onAddSource = {},
                        onRefresh = {}, onClearCache = {}, onOpenSearch = {}, onOpenSettings = {}, onOpenProfiles = {},
                        onPlayRecording = {}, onPlayDownload = { _, _, _ -> }, onPlayCatchup = { _, _, _, _ -> },
                        activeProfileName = "Principal",
                    )
                }
            }
        }
        activity.window.decorView.dispatchWindowFocusChanged(true)
        settle(40)
        save(activity, "$name-0")
        settle(40)
        save(activity, "$name-0")
        if (television) {
            // El arnés arranca en modo táctil; un televisor no
            val owner = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            owner.isFocusableInTouchMode = true
            println("FOCO inicial: ${owner.requestFocus()} ${owner.hasFocus()} tactil=${owner.isInTouchMode}")
        }
        keys.forEachIndexed { i, code ->
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            settle(10)
            save(activity, "$name-${i + 1}")
        }
    }

    private fun settle(rounds: Int) = repeat(rounds) {
        Thread.sleep(50)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
    }

    private fun save(activity: ComponentActivity, name: String) {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun art(app: Application, name: String, hue: Float, w: Int, h: Int): String {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            Color.HSVToColor(floatArrayOf(hue % 360, 0.5f, 0.85f)), Color.HSVToColor(floatArrayOf((hue + 50) % 360, 0.8f, 0.3f)), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        paint.color = Color.argb(150, 20, 20, 30)
        for (x in listOf(0.25f, 0.5f, 0.75f)) {
            canvas.drawCircle(w * x, h * 0.38f, minOf(w, h) * 0.11f, paint)
            canvas.drawRoundRect(w * x - w * 0.09f, h * 0.52f, w * x + w * 0.09f, h * 1.1f, 40f, 40f, paint)
        }
        val file = File(app.cacheDir, "$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return "file://${file.absolutePath}"
    }

    private companion object {
        val CHANNELS = listOf("Canal Uno" to "Película: Turno de noche", "TVN" to "Noticias de la tarde", "Mega" to "Teleserie de ejemplo", "Chilevision" to "Concurso en vivo", "Canal 13" to "Matinal del verano", "La Red" to null, "Canal 13C" to null)
        val MOVIES = listOf("Turno de noche", "La última frontera", "Mar adentro del sur", "El faro dormido", "Ruta 5", "Cielo de cobre",
            "Los que esperan", "Volver a Chiloé", "Tormenta blanca", "Un lugar lejano", "Doble filo", "La casa del cerro")
        val SERIES = listOf("Puerto Gris", "Los Andes", "Código Norte", "Vecinos", "La Herencia", "Sala 4", "Punto Ciego", "Marea Alta", "El Archivo", "Tierra Seca")
    }
}
