package org.dmatprep.practice.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.ai.Credentials
import org.dmatprep.practice.ai.Model
import org.dmatprep.practice.ai.Provider
import org.dmatprep.practice.ai.SearchCredentials
import org.dmatprep.practice.ai.SearchGrounding
import org.dmatprep.practice.ai.SearchProvider
import org.dmatprep.practice.data.ColorMode
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun NameScreen(model: PrepViewModel) {
    var name by rememberSaveable { mutableStateOf(model.settings.name) }
    Page {
        Spacer(Modifier.height(46.dp))
        Text("What’s your name?", style = MaterialTheme.typography.headlineLarge)
        OutlinedTextField(
            name, { name = it.take(40) }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { model.name(name) })
        )
        Primary("Continue", { model.name(name) }, Modifier.fillMaxWidth(), name.isNotBlank())
    }
}

@Composable
internal fun KeyScreen(model: PrepViewModel) {
    Page {
        Spacer(Modifier.height(30.dp))
        Text("Add an API key", style = MaterialTheme.typography.headlineLarge)
        Text("General is locked without a key. The dMAT PDF bank is always available.", style = MaterialTheme.typography.bodyLarge)
        Panel { ApiForm(model, null, model::finishOnboarding, button = "Continue") }
        TextButton(onClick = model::finishOnboarding, modifier = Modifier.align(Alignment.CenterHorizontally), enabled = !model.busy) {
            Text("Skip")
        }
    }
}

@Composable
internal fun SettingsScreen(model: PrepViewModel) {
    val settings = model.settings
    val current = model.credential
    var editKey by rememberSaveable { mutableStateOf(false) }
    var removeKey by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun chooseTime() {
        val initial = settings.reminder ?: LocalTime.of(19, 0)
        TimePickerDialog(context, { _, hour, minute ->
            model.updateSettings { it.copy(reminder = LocalTime.of(hour, minute)) }
            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }, initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(context)).show()
    }

    if (removeKey) AlertDialog(
        onDismissRequest = { removeKey = false }, title = { Text("Remove active model?") },
        text = { Text(if (model.savedModels.size > 1) "The next saved model will become active." else "General lessons and chat will require a key. The PDF bank will stay available.") },
        confirmButton = { TextButton(onClick = { model.saveKey(null) { removeKey = false; editKey = false } }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { removeKey = false }) { Text("Cancel") } }
    )
    Page {
        PageHeader("Settings", back = model::closeSettings)
        Panel {
            Text("AI models", style = MaterialTheme.typography.titleLarge)
            if (current == null || editKey) {
                if (current == null) Text("A key unlocks General lessons.", style = MaterialTheme.typography.bodyMedium)
                ApiForm(model, current?.provider, { editKey = false }, button = "Save model", useSavedKey = true)
                if (editKey) TextButton(onClick = { editKey = false }) { Text("Cancel") }
            } else {
                SavedModelPicker(model)
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editKey = true }) { Text("Add model") }
                    TextButton(onClick = { removeKey = true }) { Text("Remove") }
                }
                HorizontalDivider()
                Text("Today’s API usage", style = MaterialTheme.typography.labelLarge)
                Text("${model.usage.requests} requests · ${model.usage.tokens} reported tokens", style = MaterialTheme.typography.bodyMedium)
            }
            if (current != null) {
                HorizontalDivider()
                SearchKeyForm(model)
            }
        }
        Panel {
            Text("Appearance", style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ColorMode.entries.forEach { color ->
                    FilterChip(
                        selected = settings.color == color,
                        onClick = { model.updateSettings { it.copy(color = color) } },
                        label = { Text(color.title) }
                    )
                }
            }
            Toggle("Reduced motion", settings.reducedMotion) { enabled -> model.updateSettings { it.copy(reducedMotion = enabled) } }
            Toggle("Sound", settings.sound) { enabled -> model.updateSettings { it.copy(sound = enabled) } }
            Toggle("Haptics", settings.haptics) { enabled -> model.updateSettings { it.copy(haptics = enabled) } }
        }
        Panel {
            Text("Reminders", style = MaterialTheme.typography.titleLarge)
            Toggle("Daily reminder", settings.reminder != null) { enabled ->
                if (enabled) chooseTime() else model.updateSettings { it.copy(reminder = null) }
            }
            settings.reminder?.let { time ->
                ActionRow("Reminder time", time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)), ::chooseTime)
                Text("Includes streak warnings and a weekly summary.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SearchKeyForm(model: PrepViewModel) {
    val saved = model.searchCredential
    var editing by remember { mutableStateOf(false) }
    Text("Web grounding", style = MaterialTheme.typography.labelLarge)
    if (!editing) {
        ActionRow(saved?.provider?.title ?: "Add search key", if (saved != null) "Change" else null) { editing = true }
        if (saved != null) TextButton(onClick = { model.saveSearchKey(null) {} }, enabled = !model.busy) {
            Text("Remove search key")
        }
    } else {
        var provider by remember { mutableStateOf(saved?.provider ?: SearchProvider.TAVILY) }
        var key by remember { mutableStateOf("") }
        Text("Optional. Up to ${SearchGrounding.DAILY_LIMIT} searches per day from this app.",
            style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchProvider.entries.forEach { item ->
                FilterChip(selected = provider == item, onClick = {
                    if (provider != item) { provider = item; key = "" }
                }, label = { Text(item.title) })
            }
        }
        OutlinedTextField(key, { key = it.take(512) }, label = { Text("Search API key") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        Primary("Save search key", {
            model.saveSearchKey(SearchCredentials(provider, key.trim())) { editing = false }
        }, Modifier.fillMaxWidth(), key.isNotBlank() && !model.busy)
        TextButton(onClick = { editing = false }) { Text("Cancel") }
    }
    if (model.error == "Could not save the search key.") {
        Text("Could not save the search key.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = value, onCheckedChange = change, modifier = Modifier.semantics { contentDescription = label })
    }
}

@Composable
private fun ApiForm(
    model: PrepViewModel, existingProvider: Provider?, onSaved: () -> Unit, button: String, useSavedKey: Boolean = false
) {
    var provider by remember { mutableStateOf(existingProvider ?: Provider.GEMINI) }
    var key by remember { mutableStateOf("") }
    var choices by remember { mutableStateOf<List<Model>>(emptyList()) }
    var selected by remember { mutableStateOf<Model?>(null) }
    var loading by remember { mutableStateOf(false) }
    var lookupError by remember { mutableStateOf<String?>(null) }
    var providerMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val savedKey = if (useSavedKey) model.savedModels.firstOrNull { it.provider == provider }?.key else null
    val effectiveKey = key.trim().ifBlank { savedKey.orEmpty() }

    DisposableEffect(Unit) { onDispose { model.cancelModelLookup() } }

    fun resetModels() {
        model.cancelModelLookup()
        loading = false
        choices = emptyList()
        selected = null
        lookupError = null
    }

    fun lookup() {
        if (effectiveKey.isBlank() || loading) return
        focus.clearFocus()
        loading = true
        lookupError = null
        model.listModels(provider, effectiveKey) { list, error ->
            loading = false
            choices = list.orEmpty()
            selected = choices.firstOrNull()
            lookupError = error
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Box {
            ActionRow("Provider", provider.title) { providerMenu = true }
            DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                Provider.entries.forEach { item ->
                    DropdownMenuItem(text = { Text(item.title) }, onClick = {
                        providerMenu = false
                        if (item != provider) { provider = item; key = ""; resetModels() }
                    })
                }
            }
        }
        OutlinedTextField(
            value = key, onValueChange = { key = it.take(512); resetModels() },
            label = { Text(if (savedKey != null) "New API key (optional)" else "API key") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            shape = MaterialTheme.shapes.medium, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { lookup() })
        )
        if (selected == null) Primary(
            if (loading) "Loading models…" else "Find models", ::lookup, Modifier.fillMaxWidth(), effectiveKey.isNotBlank() && !loading
        )
        if (selected != null) {
            ActionRow("Model") { modelMenu = true }
            if (modelMenu) AlertDialog(
                onDismissRequest = { modelMenu = false }, title = { Text("Choose a model") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(choices, key = { it.id }) { item ->
                            ActionRow(item.label, if (item.id == selected?.id) "✓" else null) {
                                selected = item
                                modelMenu = false
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { modelMenu = false }) { Text("Close") } }
            )
            Text(checkNotNull(selected).label, style = MaterialTheme.typography.bodyMedium)
            Primary(button, {
                selected?.let { model.saveKey(Credentials(provider, effectiveKey, it.id), onSaved) }
            }, Modifier.fillMaxWidth(), !model.busy)
        }
        (lookupError ?: model.error)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}
