/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.update

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.opentv.BuildConfig
import app.opentv.core.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The one-line entry point: drop [UpdateGate] into the top-level layout and a sideloaded
 * install will notice and offer its own updates. It renders nothing until there is something
 * to say, so it is safe to place unconditionally over the whole app.
 */
@Composable
fun UpdateGate(paused: Boolean = false, viewModel: UpdateViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    // MM IPTV: mientras se ve un canal o una película no se interrumpe; el aviso espera
    // y aparece al salir del reproductor.
    if (paused && state is UpdateUiState.Available) return

    when (val s = state) {
        UpdateUiState.Idle -> Unit

        is UpdateUiState.Available -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            confirmButton = { TextButton(onClick = viewModel::install) { Text("Actualizar") } },
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text("Más tarde") } },
            title = { Text("Hay una actualización") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("MM IPTV ${s.update.versionName} está disponible. Tienes la ${BuildConfig.VERSION_NAME}.")
                    if (s.update.notes.isNotBlank()) {
                        Text(
                            text = s.update.notes,
                            modifier = Modifier.padding(top = 12.dp),
                            maxLines = 12,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )

        is UpdateUiState.Downloading -> AlertDialog(
            onDismissRequest = {}, // a download in flight should not be dismissed by a stray click
            confirmButton = {},
            title = { Text("Descargando actualización…") },
            text = {
                Column {
                    if (s.fraction >= 0f) {
                        LinearProgressIndicator(
                            progress = { s.fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("${(s.fraction * 100).toInt()}%", Modifier.padding(top = 8.dp))
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            },
        )

        is UpdateUiState.Failed -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            confirmButton = { TextButton(onClick = viewModel::install) { Text("Reintentar") } },
            dismissButton = { TextButton(onClick = viewModel::dismiss) { Text("Cerrar") } },
            title = { Text("No se pudo actualizar") },
            text = { Text("No se pudo descargar la actualización. Revisa la conexión e inténtalo de nuevo.") },
        )
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data class Available(val update: UpdateChecker.Update) : UpdateUiState
    data class Downloading(val update: UpdateChecker.Update, val fraction: Float) : UpdateUiState
    data class Failed(val update: UpdateChecker.Update) : UpdateUiState
}

/**
 * One shared update state so the manual "check for updates" (About) and the automatic gate speak
 * with one voice. A manual check that finds a build flips this, and [UpdateGate] — mounted over the
 * whole app — shows the dialog wherever the user is standing. Previously the two had separate state
 * (and the gate was throttled to a 6-hour check), so a manual find never actually prompted.
 */
object UpdateHub {
    val state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
}

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)
    private val checker = UpdateChecker(graph.httpClient, BuildConfig.VERSION_NAME)
    private val installer = ApkInstaller(graph.httpClient)

    // Backed by the shared hub so a manual check from About lights up this same gate.
    private val _state = UpdateHub.state
    val state = _state.asStateFlow()

    // MM IPTV: revisa al abrir y luego cada hora mientras la app siga abierta (un TV box puede
    // dejarla abierta por días). Si el usuario eligió "Más tarde", esa misma versión no vuelve a
    // avisar hasta pasadas 6 horas.
    init {
        viewModelScope.launch {
            while (true) {
                checkThrottled()
                kotlinx.coroutines.delay(CHECK_INTERVAL_MS)
            }
        }
    }

    private val prefs get() = getApplication<Application>()
        .getSharedPreferences("opentv", Context.MODE_PRIVATE)

    private suspend fun checkThrottled() {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS - 60_000L) return
        if (_state.value !is UpdateUiState.Idle) return

        val update = checker.check()
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
        if (update == null) return
        val snoozed = prefs.getString(KEY_SNOOZED_VERSION, null) == update.versionName &&
            now - prefs.getLong(KEY_SNOOZED_AT, 0L) < SNOOZE_MS
        if (!snoozed) _state.value = UpdateUiState.Available(update)
    }

    fun install() {
        val update = when (val s = _state.value) {
            is UpdateUiState.Available -> s.update
            is UpdateUiState.Failed -> s.update
            is UpdateUiState.Downloading -> s.update
            UpdateUiState.Idle -> return
        }
        viewModelScope.launch {
            _state.value = UpdateUiState.Downloading(update, 0f)
            runCatching {
                installer.downloadAndInstall(
                    context = getApplication(),
                    url = update.apkUrl,
                    expectedBytes = update.apkSizeBytes,
                ) { fraction -> _state.value = UpdateUiState.Downloading(update, fraction) }
            }.onSuccess {
                // The system installer is now front-and-centre; step our dialog aside.
                _state.value = UpdateUiState.Idle
            }.onFailure {
                _state.value = UpdateUiState.Failed(update)
            }
        }
    }

    fun dismiss() {
        (_state.value as? UpdateUiState.Available)?.let {
            prefs.edit()
                .putString(KEY_SNOOZED_VERSION, it.update.versionName)
                .putLong(KEY_SNOOZED_AT, System.currentTimeMillis())
                .apply()
        }
        _state.value = UpdateUiState.Idle
    }

    private companion object {
        const val KEY_LAST_CHECK = "last_update_check"
        const val KEY_SNOOZED_VERSION = "update_snoozed_version"
        const val KEY_SNOOZED_AT = "update_snoozed_at"
        const val CHECK_INTERVAL_MS = 60 * 60 * 1000L // 1 hora
        const val SNOOZE_MS = 6 * 60 * 60 * 1000L // 6 horas
    }
}
