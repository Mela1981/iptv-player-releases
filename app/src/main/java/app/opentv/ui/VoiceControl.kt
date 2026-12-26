/*
 * MM IPTV — órdenes por voz: escuchar, entender y hacer.
 * Basado en OpenTV (GPL-3.0-or-later); este archivo se distribuye bajo la misma licencia.
 */
package app.opentv.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.opentv.R
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Channel
import app.opentv.data.model.Programme
import app.opentv.data.model.shownName
import app.opentv.voice.VoiceCommand
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class VoicePlace(val key: String) {
    HOME("home"), LIVE("live"), MOVIES("movies"), SERIES("series"), HISTORY("history"), SETTINGS("settings")
}

/**
 * Abre el reconocimiento de voz del propio equipo y entrega lo que oyó, de lo más a lo menos
 * probable. La app no graba ni pide permiso de micrófono: de eso se encarga el servicio del equipo.
 */
@Composable
internal fun rememberVoiceInput(onHeard: (List<String>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val current by rememberUpdatedState(onHeard)
    val prompt = stringResource(R.string.voice_prompt)
    val missing = stringResource(R.string.voice_missing)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.filter { it.isNotBlank() }
                ?.takeIf { it.isNotEmpty() }?.let { current(it) }
        }
    }
    return {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CL")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        // ActivityNotFoundException, o SecurityException en algunos equipos: no hay con qué escuchar
        try {
            launcher.launch(intent)
        } catch (_: RuntimeException) {
            Toast.makeText(context, missing, Toast.LENGTH_LONG).show()
        }
    }
}

private data class GuideHit(val programme: Programme, val channel: Channel)
private data class VoiceAnswer(val title: String, val hits: List<GuideHit>)

private sealed interface Outcome {
    data class Tune(val channel: Channel) : Outcome
    data class Show(val answer: VoiceAnswer) : Outcome
    data class Search(val text: String) : Outcome
    data class Go(val place: VoicePlace) : Outcome
    data class Nothing(val text: String) : Outcome
}

private const val DAY = 24 * 60 * 60 * 1000L

private suspend fun resolve(graph: ServiceLocator.Graph, heard: List<String>): Outcome? {
    val command = VoiceCommand.parse(heard.first()) ?: return null
    val now = System.currentTimeMillis()

    suspend fun channelFor(texts: List<String>, all: List<Channel>): Channel? {
        val byName = all.asReversed().associateBy { it.shownName }
        // En orden: los canales de Chile van primero, así que ganan si el nombre se repite
        val names = all.map { it.shownName }.distinct()
        return texts.firstNotNullOfOrNull { VoiceCommand.pickChannel(it, names) }?.let(byName::get)
    }

    return when (command) {
        is VoiceCommand.Go -> VoicePlace.entries.firstOrNull { it.key == command.place }?.let(Outcome::Go)
        is VoiceCommand.Search -> Outcome.Search(command.text)
        is VoiceCommand.Play -> {
            // Si la primera versión de lo oído no es un canal, puede que lo sea la segunda
            val texts = heard.mapNotNull { (VoiceCommand.parse(it) as? VoiceCommand.Play)?.text }
            channelFor(texts, VisibleLive.load(graph).all())?.let(Outcome::Tune) ?: Outcome.Search(command.text)
        }
        is VoiceCommand.WhatsOn -> {
            val texts = heard.mapNotNull { (VoiceCommand.parse(it) as? VoiceCommand.WhatsOn)?.channel }
            val channel = channelFor(texts, VisibleLive.load(graph).all()) ?: return Outcome.Search(command.channel)
            val next = channel.epgCandidates.firstNotNullOfOrNull { id ->
                graph.epgRepository.upcoming(id, now, 6).takeIf { it.isNotEmpty() }
            }.orEmpty()
            // Sin guía, lo más útil es mostrar el canal mismo
            if (next.isEmpty()) Outcome.Tune(channel)
            else Outcome.Show(VoiceAnswer(channel.shownName, next.map { GuideHit(it, channel) }))
        }
        is VoiceCommand.Find -> {
            val byGuide = HashMap<String, Channel>()
            for (channel in VisibleLive.load(graph).all()) {
                for (id in channel.epgCandidates) byGuide.putIfAbsent(id, channel)
            }
            val hits = VoiceCommand.titleTerms(command.text).flatMap { term ->
                graph.database.programmes().findByTitle(VoiceCommand.likePattern(term), now, now + DAY, 300)
                    .filter { VoiceCommand.titleMatches(it.title, term) }
            }.mapNotNull { p -> byGuide[p.epgChannelId]?.let { GuideHit(p, it) } }
                .distinctBy { it.channel.id to it.programme.startUtcMillis }
                .sortedBy { it.programme.startUtcMillis }
                .take(30)
            if (hits.isEmpty()) Outcome.Nothing(command.text) else Outcome.Show(VoiceAnswer(command.text, hits))
        }
    }
}

/** Escucha una orden y la cumple. Devuelve la función que empieza a escuchar. */
@Composable
internal fun rememberVoiceCommands(
    onPlayChannel: (Channel) -> Unit,
    onSearch: (String) -> Unit,
    onGo: (VoicePlace) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val graph = ServiceLocator.get(context)
    val scope = rememberCoroutineScope()
    var answer by remember { mutableStateOf<VoiceAnswer?>(null) }

    answer?.let { shown ->
        VoiceAnswerDialog(shown, onDismiss = { answer = null }) { channel ->
            answer = null
            onPlayChannel(channel)
        }
    }

    val escuchar = rememberVoiceInput { heard ->
        scope.launch {
            val outcome = try {
                withContext(Dispatchers.IO) { resolve(graph, heard) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Outcome.Search(heard.first())
            }
            when (outcome) {
                is Outcome.Tune -> onPlayChannel(outcome.channel)
                is Outcome.Search -> onSearch(outcome.text)
                is Outcome.Go -> onGo(outcome.place)
                is Outcome.Show -> answer = outcome.answer
                is Outcome.Nothing ->
                    Toast.makeText(context, context.getString(R.string.voice_nothing, outcome.text), Toast.LENGTH_LONG).show()
                null -> Unit
            }
        }
    }
    return { if (app.opentv.licencia.Licencia.permite("Órdenes por voz")) escuchar() }
}

/** Botón de la TV: con texto, para que se entienda desde el sillón. */
@Composable
internal fun VoiceButton(onListen: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFE10600)).focusRing(CircleShape).clickable(onClick = onListen),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Mic, stringResource(R.string.voice_speak), tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun VoiceAnswerDialog(answer: VoiceAnswer, onDismiss: () -> Unit, onPlay: (Channel) -> Unit) {
    val now = remember(answer) { System.currentTimeMillis() }
    val first = remember { FocusRequester() }
    LaunchedEffect(answer) { runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF15171D)).padding(16.dp)) {
            Text(stringResource(R.string.voice_results), style = MaterialTheme.typography.labelLarge, color = Color(0xFFA7ABB5))
            Text(
                answer.title.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(answer.hits) { i, hit ->
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                            .clip(shape).background(Color(0xFF242730)).focusRing(shape)
                            .clickable { onPlay(hit.channel) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelLogo(hit.channel, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(hit.programme.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(hit.channel.shownName, style = MaterialTheme.typography.bodySmall, color = Color(0xFFA7ABB5), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(10.dp))
                        val live = hit.programme.isLiveAt(now)
                        Text(
                            if (live) stringResource(R.string.voice_now) else remember(hit) {
                                val start = Date(hit.programme.startUtcMillis)
                                val sameDay = SimpleDateFormat("yyyyMMdd", Locale.ROOT).let { it.format(start) == it.format(Date(now)) }
                                SimpleDateFormat(if (sameDay) "HH:mm" else "EEE HH:mm", Locale("es", "CL")).format(start)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (live) Color(0xFFFF5A52) else Color.White,
                        )
                    }
                }
            }
        }
    }
}
