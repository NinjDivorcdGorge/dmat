package org.dmatprep.practice.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.Screen

@Composable
internal fun SavedModelPicker(model: PrepViewModel) {
    val active = model.credential ?: return
    var picking by remember { mutableStateOf(false) }
    ActionRow("Active model") { picking = true }
    Text("${active.provider.title} · ${active.model}", style = MaterialTheme.typography.bodyMedium)
    if (picking) AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text("Saved models") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(model.savedModels) { entry ->
                    ActionRow("${entry.provider.title} · ${entry.model}", if (entry == active) "✓" else null) {
                        picking = false
                        model.selectModel(entry)
                    }
                }
            }
        },
        confirmButton = { TextButton({ picking = false }) { Text("Close") } }
    )
}

@Composable
internal fun ChatScreen(model: PrepViewModel) {
    if (model.credential == null) {
        Page {
            PageHeader("Study chat", back = model::closeChat)
            Text("Add an AI model in Settings to chat.")
            Primary("Open Settings", { model.show(Screen.SETTINGS) }, Modifier.fillMaxWidth())
        }
        return
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), model::attachToChat)
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current
    val palette = MaterialTheme.colorScheme
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(model.chatMessages.size, model.chatBusy) {
        if (model.chatMessages.isNotEmpty()) list.scrollToItem(model.chatMessages.lastIndex)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 650.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
            PageHeader("Study chat", back = model::closeChat)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { SavedModelPicker(model) }
                TextButton({ confirmClear = true }, enabled = !model.chatBusy && model.chatMessages.isNotEmpty()) {
                    Text("Clear chat")
                }
            }
            Text("Recent messages and new attachments go to the selected provider when you send.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
                contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (model.chatMessages.isEmpty()) item {
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LessonCompass(Modifier, palette.primary)
                            Text("What are you working on?", style = MaterialTheme.typography.titleMedium)
                        }
                        AssistChip(onClick = { model.chatInput = "Walk me through " }, label = { Text("Work through a problem") })
                    }
                }
                items(model.chatMessages) { entry ->
                    val mine = entry.model == null
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Surface(Modifier.fillMaxWidth(if (mine) .84f else .95f), shape = MaterialTheme.shapes.medium,
                            color = if (mine) palette.primaryContainer else palette.surfaceContainer,
                            contentColor = if (mine) palette.onPrimaryContainer else palette.onSurface) {
                            Column(Modifier.padding(12.dp)) {
                                entry.model?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                                entry.files.forEach { Text(it, style = MaterialTheme.typography.labelMedium) }
                                Text(entry.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
            for (attachment in model.chatAttachments) {
                ActionRow(attachment.name, "Remove") { model.removeChatAttachment(attachment) }
            }
            TextButton(
                onClick = { picker.launch(arrayOf("image/jpeg", "image/png", "image/webp", "text/plain", "text/markdown", "text/csv")) },
                enabled = !model.chatBusy && !model.readingAttachment && model.chatAttachments.size < 3
            ) { Text(if (model.readingAttachment) "Reading files?" else "Attach files") }
            (model.chatError ?: model.error)?.let { Text(it, color = palette.error, style = MaterialTheme.typography.bodyMedium) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(model.chatInput, { model.chatInput = it.take(4000) }, Modifier.weight(1f),
                    enabled = !model.chatBusy, label = { Text("Study question") }, maxLines = 4)
                Primary(if (model.chatBusy) "Sending…" else "Send", {
                    focus.clearFocus()
                    model.sendChat()
                }, enabled = !model.chatBusy && !model.busy && !model.readingAttachment &&
                    (model.chatInput.isNotBlank() || model.chatAttachments.isNotEmpty()))
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, title = { Text("Clear chat?") },
        text = { Text("This removes the conversation from this device.") },
        confirmButton = { TextButton({ model.clearChat(); confirmClear = false }) { Text("Clear") } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } }
    )
}
