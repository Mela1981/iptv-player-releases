/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.opentv.R
import app.opentv.ui.ProfilesViewModel
import app.opentv.ui.channels.OnScreenKeyboard

/**
 * Who's watching. Add, rename, remove and switch between local profiles; the active one decides
 * whose continue-watching and watched state is in play across the app.
 */
@Composable
fun ProfilesScreen(
    onBack: () -> Unit,
    viewModel: ProfilesViewModel = viewModel(),
) {
    val profiles by viewModel.profiles.collectAsState()
    val activeId by viewModel.activeProfileId.collectAsState()

    // null = list; NEW = adding; a positive id = renaming that profile.
    var editing by remember { mutableStateOf<Long?>(null) }
    // MM IPTV: PIN por perfil (pinFor = crear o quitar PIN; askFor = pedir PIN para cambiarse).
    val context = androidx.compose.ui.platform.LocalContext.current
    var pinVersion by remember { mutableStateOf(0) }
    var pinFor by remember { mutableStateOf<Long?>(null) }
    var askFor by remember { mutableStateOf<Long?>(null) }

    pinFor?.let { id ->
        PinDialog(
            title = if (ProfilePins.get(context, id).isBlank()) "Crear PIN del perfil" else "Nuevo PIN (déjalo vacío para quitarlo)",
            allowEmpty = ProfilePins.get(context, id).isNotBlank(),
            onDismiss = { pinFor = null },
            onOk = { pin -> ProfilePins.set(context, id, pin); pinVersion++; pinFor = null; true },
        )
    }
    askFor?.let { id ->
        PinDialog(
            title = "PIN de " + (profiles.firstOrNull { it.id == id }?.name ?: "perfil"),
            allowEmpty = false,
            onDismiss = { askFor = null },
            onOk = { pin -> if (pin == ProfilePins.get(context, id)) { viewModel.select(id); askFor = null; true } else false },
        )
    }

    editing?.let { target ->
        NameEntry(
            initial = if (target == NEW) "" else profiles.firstOrNull { it.id == target }?.name.orEmpty(),
            heading = if (target == NEW) stringResource(R.string.profiles_new_heading) else stringResource(R.string.profiles_rename_heading),
            onCancel = { editing = null },
            onSave = { name ->
                if (target == NEW) viewModel.addProfile(name) else viewModel.rename(target, name)
                editing = null
            },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.profiles_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            Button(onClick = { editing = NEW }) { Text(stringResource(R.string.profiles_add)) }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.common_done)) }
        }

        Spacer(Modifier.height(20.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 760.dp),
        ) {
            items(profiles, key = { it.id }) { profile ->
                val active = profile.id == activeId
                Card {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                profile.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (active) {
                                Text(
                                    stringResource(R.string.profiles_active),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        val hasPin = pinVersion >= 0 && ProfilePins.get(context, profile.id).isNotBlank()
                        if (!active) {
                            TextButton(onClick = {
                                if (hasPin) askFor = profile.id else viewModel.select(profile.id)
                            }) { Text((if (hasPin) "🔒 " else "") + stringResource(R.string.profiles_use)) }
                        }
                        if (active) {
                            TextButton(onClick = { pinFor = profile.id }) { Text(if (hasPin) "Cambiar PIN" else "Poner PIN") }
                        }
                        TextButton(onClick = { editing = profile.id }) { Text(stringResource(R.string.profiles_rename)) }
                        if (profile.id != 1L) {
                            TextButton(onClick = { viewModel.remove(profile.id) }) { Text(stringResource(R.string.common_remove)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NameEntry(
    initial: String,
    heading: String,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(heading, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(20.dp))
            Text(
                name.ifEmpty { "…" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            Button(enabled = name.isNotBlank(), onClick = { onSave(name) }) { Text(stringResource(R.string.common_save)) }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
        }
        Spacer(Modifier.height(24.dp))
        OnScreenKeyboard(
            onKey = { if (name.length < 24) name += it },
            onSpace = { if (name.length < 24) name += " " },
            onBackspace = { name = name.dropLast(1) },
            onClear = { name = "" },
            value = name,
        )
    }
}

private const val NEW = -1L


/** MM IPTV: PIN de cada perfil, guardado en el equipo. */
object ProfilePins {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("mm_profile_pins", android.content.Context.MODE_PRIVATE)
    fun get(c: android.content.Context, id: Long): String = prefs(c).getString("pin_$id", "").orEmpty()
    fun set(c: android.content.Context, id: Long, pin: String) { prefs(c).edit().putString("pin_$id", pin).apply() }
}

/** onOk devuelve true si el PIN se aceptó (o Unit para cerrar siempre). */
@Composable
private fun PinDialog(title: String, allowEmpty: Boolean, onDismiss: () -> Unit, onOk: (String) -> Any) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = pin,
                    onValueChange = { v -> pin = v.filter { it.isDigit() }.take(8); wrong = false },
                    label = { Text("PIN (4 a 8 números)") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword,
                    ),
                )
                if (wrong) Text("PIN incorrecto", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = pin.length >= 4 || (allowEmpty && pin.isEmpty()),
                onClick = { if (onOk(pin) == false) { wrong = true; pin = "" } },
            ) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
