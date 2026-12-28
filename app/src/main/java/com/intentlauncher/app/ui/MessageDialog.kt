package com.intentlauncher.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.intentlauncher.app.execution.MessageContacts
import com.intentlauncher.app.intent.LauncherIntent
import com.intentlauncher.app.intent.MessageDraft
import com.intentlauncher.app.intent.Messenger
import com.intentlauncher.app.intent.Recipient
import com.intentlauncher.app.intent.RecipientMatches
import com.intentlauncher.app.voice.WakeWord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MessageDialog(
    request: LauncherIntent.ComposeMessage,
    confirm: (MessageDraft) -> Unit,
    cancel: () -> Unit,
) {
    val context = LocalContext.current
    val contacts = remember { MessageContacts(context) }
    val scope = rememberCoroutineScope()
    var matches by remember { mutableStateOf(emptyList<Recipient>()) }
    var selected by remember {
        mutableStateOf(RecipientMatches.international(request.recipient)?.let { Recipient(it, it) })
    }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }

    fun load(picked: Boolean, query: () -> List<Recipient>) {
        busy = true
        notice = ""
        scope.launch {
            try {
                val rows = withContext(Dispatchers.IO) { query() }
                if (picked) selected = rows.singleOrNull() else matches = rows
                if (rows.isEmpty()) notice = if (picked) "Couldn’t read that number. Include the country code."
                    else "No matching number found. Choose a contact or enter a number."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice = "Contacts unavailable. Enter a number with its country code."
            } finally {
                busy = false
            }
        }
    }

    fun find() = load(false) { contacts.find(request.recipient) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) find() else notice = "Access is off. Pick one contact or enter the number."
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val uri = it.data?.data
        if (uri != null && it.resultCode == android.app.Activity.RESULT_OK) {
            load(true) { listOfNotNull(contacts.picked(uri)) }
        }
    }
    LaunchedEffect(Unit) {
        if (selected == null && contacts.permitted()) find()
    }
    MessageReview(request, matches, selected, busy, notice,
        onFind = {
            if (contacts.permitted()) find() else permission.launch(Manifest.permission.READ_CONTACTS)
        },
        onPick = {
            try {
                picker.launch(contacts.picker())
            } catch (_: RuntimeException) {
                notice = "No contact picker available. Enter a number instead."
            }
        },
        onSelect = { selected = it; notice = "" },
        confirm = { if (WakeWord.unlocked(context)) confirm(it) },
        cancel = cancel,
    )
}

@Composable
internal fun MessageReview(
    request: LauncherIntent.ComposeMessage,
    matches: List<Recipient>,
    selected: Recipient?,
    busy: Boolean,
    notice: String,
    onFind: () -> Unit,
    onPick: () -> Unit,
    onSelect: (Recipient?) -> Unit,
    confirm: (MessageDraft) -> Unit,
    cancel: () -> Unit,
) {
    var app by remember { mutableStateOf(request.app) }
    var body by remember { mutableStateOf(request.body) }
    var manual by remember { mutableStateOf(false) }
    var number by remember { mutableStateOf("") }
    val destination = app
    val draft = if (selected != null && destination != null) MessageDraft(selected, destination, body) else null
    AlertDialog(
        onDismissRequest = cancel,
        title = {
            Text(when {
                app == null -> "Which app?"
                selected != null -> "Review message"
                matches.size > 1 -> "Which ${request.recipient}?"
                else -> "Choose recipient"
            })
        },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    destination == null -> {
                        Text("Message ${request.recipient} using")
                        Messenger.entries.forEach { choice ->
                            OutlinedButton(onClick = { app = choice }, modifier = Modifier.fillMaxWidth()) {
                                Text(choice.label)
                            }
                        }
                    }
                    selected == null -> {
                        Text("${request.recipient} · ${destination.label}", color = MaterialTheme.colorScheme.primary)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (notice.isNotBlank()) Text(notice)
                        if (manual) {
                            OutlinedTextField(
                                value = number, onValueChange = { number = it.take(28) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                label = { Text("Number including +country code") }, singleLine = true,
                            )
                            val full = RecipientMatches.international(number)
                            Button(enabled = full != null, onClick = {
                                if (full != null) onSelect(Recipient("Entered number", full))
                            }) { Text("Use number") }
                            TextButton(onClick = { manual = false }) { Text("Back to contacts") }
                        } else {
                            if (matches.isNotEmpty()) {
                                Text("Select a phone number to review.", style = MaterialTheme.typography.bodySmall)
                                matches.forEach { person ->
                                    OutlinedButton(onClick = { onSelect(person) }, modifier = Modifier.fillMaxWidth()) {
                                        Text("${person.name}\n${person.number}")
                                    }
                                }
                            } else if (!busy) {
                                Text("Find matches on this phone with Contacts access, or pick one number without granting access.",
                                    style = MaterialTheme.typography.bodySmall)
                                Button(onClick = onFind, modifier = Modifier.fillMaxWidth()) { Text("Find matches") }
                            }
                            OutlinedButton(onClick = onPick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text("Pick one contact")
                            }
                            TextButton(onClick = { manual = true }, enabled = !busy) { Text("Enter number") }
                        }
                        if (request.app == null) TextButton(onClick = { app = null }) { Text("Change app") }
                    }
                    else -> {
                        Text("Requested · ${request.recipient}", style = MaterialTheme.typography.bodySmall)
                        Text(selected.name, style = MaterialTheme.typography.titleMedium)
                        Text(selected.number, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { manual = false; onSelect(null) }) { Text("Change recipient") }
                        OutlinedTextField(
                            value = body, onValueChange = { if (it.length <= 1000) body = it },
                            label = { Text("Message (optional)") }, minLines = 2, maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("Review the chat in ${destination.label}. Only you can tap Send there.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (draft != null) {
                Button(onClick = { confirm(draft) }, enabled = draft.valid && !busy) {
                    Text("Open ${draft.app.label}")
                }
            }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}
