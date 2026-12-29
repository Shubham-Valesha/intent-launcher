package com.intentlauncher.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.intentlauncher.app.execution.CallShortcuts
import com.intentlauncher.app.execution.MessageContacts
import com.intentlauncher.app.intent.Recipient
import com.intentlauncher.app.voice.WakeWord
import kotlinx.coroutines.*

@Composable
internal fun ContactCallDialog(
    alias: String,
    dismiss: () -> Unit,
    store: CallShortcuts? = null,
    testChoices: List<Recipient>? = null,
    intercept: ((android.content.Intent) -> Unit)? = null,
) {
    val context = LocalContext.current
    val contacts = remember { MessageContacts(context) }
    val saved = remember { store ?: CallShortcuts(context) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Recipient?>(null) }
    var pending by remember { mutableStateOf<Recipient?>(null) }
    var notice by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf(emptyList<Recipient>()) }
    var finished by remember { mutableStateOf(false) }

    fun launchCall(person: Recipient) {
        if (finished) return
        if (!WakeWord.unlocked(context)) { dismiss(); return }
        try {
            val intent = CallShortcuts.intent(person)
            if (intercept != null) intercept(intent) else context.startActivity(intent)
            finished = true
            dismiss()
        } catch (_: RuntimeException) {
            busy = false
            notice = "Couldn’t start the call. Check Phone permission and your calling app."
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val person = pending
        pending = null
        if (granted && person != null) launchCall(person)
        else {
            busy = false
            notice = "Phone access is off. No call was placed."
        }
    }
    fun call(person: Recipient) {
        if (finished || !WakeWord.unlocked(context)) { dismiss(); return }
        busy = true
        if (intercept != null || context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            launchCall(person)
        } else {
            pending = person
            permission.launch(Manifest.permission.CALL_PHONE)
        }
    }
    fun load(block: suspend () -> Unit) {
        busy = true
        notice = ""
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Couldn’t read or save this shortcut. No call was placed." }
            finally { if (pending == null) busy = false }
        }
    }
    val access = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) load {
            matches = withContext(Dispatchers.IO) { contacts.find(alias) }
            if (matches.isEmpty()) notice = "No matches. Choose a contact to teach me this name."
        } else notice = "Use the contact picker to share just one number."
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) load {
            selected = withContext(Dispatchers.IO) { contacts.picked(uri) }
            if (selected == null) notice = "Choose a contact with a valid phone number."
        }
    }
    LaunchedEffect(alias) {
        if (alias.isBlank()) {
            notice = "Say one name, such as “Call Mom” or “Call Dad”."
            busy = false
        } else load {
            val person = withContext(Dispatchers.IO) { saved.find(alias) }
            if (person != null) call(person)
            else matches = testChoices ?: withContext(Dispatchers.IO) { contacts.find(alias) }
        }
    }
    if (finished) return
    AlertDialog(
        onDismissRequest = { finished = true; pending = null; dismiss() },
        title = { Text(if (alias.isEmpty()) "Who should I call?" else if (selected == null) "Who is $alias?" else "Call $alias?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (busy) Text("Checking shortcut…")
                else if (alias.isNotEmpty()) {
                    val person = selected
                    if (person == null) {
                        Text("Choose one phone number for $alias.")
                        matches.forEach { row ->
                            TextButton(onClick = { selected = row; notice = "" }) { Text(row.name + " · " + row.number) }
                        }
                        if (testChoices == null && !contacts.permitted()) {
                            TextButton(onClick = { access.launch(Manifest.permission.READ_CONTACTS) }) { Text("Find matching contacts") }
                        }
                        TextButton(onClick = {
                            try { pick.launch(contacts.picker()) }
                            catch (_: RuntimeException) { notice = "No contact picker is available." }
                        }) { Text("Choose from contacts") }
                    } else {
                        Text(person.name, style = MaterialTheme.typography.titleMedium)
                        Text(person.number)
                        TextButton(onClick = { selected = null; notice = "" }) { Text("Change number") }
                        Text("Next time, “Call $alias” will call this saved number directly. Clear shortcuts in Settings if the number changes.")
                    }
                }
                if (notice.isNotEmpty()) Text(notice, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            selected?.let { person ->
                Button(enabled = !busy, onClick = {
                    if (!busy) load {
                        withContext(Dispatchers.IO) { saved.save(alias, person) }
                        call(person)
                    }
                }) { Text("Remember and call") }
            }
        },
        dismissButton = { TextButton(onClick = { finished = true; pending = null; dismiss() }) { Text("Cancel") } },
    )
}

@Composable
internal fun ManageCallShortcuts() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    Text("CALL SHORTCUTS", style = MaterialTheme.typography.labelSmall)
    Text("Say “Call Mom” or “Call Alex” to choose a number. Saved numbers stay on this phone until cleared.", style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = { confirm = true }) { Text("Clear call shortcuts") }
    if (feedback.isNotBlank()) Text(feedback)
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Forget all call shortcuts?") },
        text = { Text("Your contacts will stay unchanged.") },
        confirmButton = { TextButton(onClick = {
            confirm = false
            scope.launch {
                feedback = withContext(Dispatchers.IO) {
                    runCatching { CallShortcuts(context).clear() }.fold({ "Call shortcuts cleared." }, { "Couldn’t clear shortcuts." })
                }
            }
        }) { Text("Forget all") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}
