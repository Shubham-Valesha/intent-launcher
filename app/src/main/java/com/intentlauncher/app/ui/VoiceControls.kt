package com.intentlauncher.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.intentlauncher.app.intent.MessageParser
import com.intentlauncher.app.voice.AgentCommand
import com.intentlauncher.app.voice.CommandProtocol
import com.intentlauncher.app.voice.LocalAgent
import com.intentlauncher.app.voice.LocalSuggestion
import com.intentlauncher.app.voice.PhoneActions
import com.intentlauncher.app.voice.Router
import com.intentlauncher.app.voice.WakeWord
import kotlinx.coroutines.*

@Composable
internal fun VoiceSettings() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("voice", Context.MODE_PRIVATE) }
    val router = remember { Router(context) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(prefs.getBoolean("wake", false) && WakeWord.permitted(context)) }
    var connected by remember { mutableStateOf(router.enabled) }
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    fun toggle(value: Boolean) {
        prefs.edit().putBoolean("wake", value).apply()
        enabled = value
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            toggle(false)
            notice = "Microphone access is off. Tap to talk or type instead."
        } else {
            scope.launch {
                busy = true
                notice = "Preparing offline wake word… Keep Settings open."
                try {
                    withContext(Dispatchers.IO) { WakeWord.install(context) { isActive } }
                    toggle(true)
                    notice = "Ready. Say “Hey Intent” on Home, then wait for the speech prompt."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    toggle(false)
                    notice = "Could not install the wake model. Check your connection and free space."
                } finally { busy = false }
            }
        }
    }

    val hasModel = LocalAgent.installed(context)
    var offline by remember { mutableStateOf(hasModel && prefs.getBoolean("offline", true)) }
    if (hasModel) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("FunctionGemma · Offline", Modifier.weight(1f))
            Switch(checked = offline, onCheckedChange = {
                offline = it
                prefs.edit().putBoolean("offline", it).apply()
            })
        }
        Text("English speech and commands stay on this phone. Disable to use Android speech and optional OpenRouter.",
            style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
    }
    Text("VOICE", style = MaterialTheme.typography.labelSmall)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Listen for “Hey Intent”", Modifier.weight(1f))
        Switch(
            checked = enabled,
            enabled = !busy,
            onCheckedChange = {
                if (it) permission.launch(Manifest.permission.RECORD_AUDIO)
                else { toggle(false); notice = "Wake word off." }
            },
        )
    }
    Text(
        if (offline) "Say “Hey Intent”, wait for Listening, then speak. Uses the microphone only on unlocked Home."
        else "Uses the microphone on unlocked Home only. First use downloads a 40 MB English Vosk model. " +
            "Wake detection is local. Android’s speech service may process commands online.",
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(18.dp))
    if (!offline) {
        Text("OPENROUTER", style = MaterialTheme.typography.labelSmall)
        Text(
            "Saving a key enables GPT-4.1 Nano. Voice transcripts and requests you submit with Ask agent " +
                "go to OpenRouter and its model provider. Charges may apply. No audio or app list is sent by the launcher.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (!connected) {
            OutlinedTextField(
                value = key,
                onValueChange = { key = it.trim().take(240) },
                label = { Text("OpenRouter API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TextButton(
            enabled = !busy && (connected || key.isNotBlank()),
            onClick = {
                val remove = connected
                val token = key
                key = ""
                scope.launch {
                    busy = true
                    try {
                        withContext(Dispatchers.IO) { if (remove) router.remove() else router.save(token) }
                        connected = router.enabled
                        notice = if (connected) "Key encrypted on this device." else "Key removed. Local commands only."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        notice = "Could not update credentials. Check the key and try again."
                    } finally { busy = false }
                }
            },
        ) { Text(if (connected) "Remove key and disable agent" else "Save key and enable agent") }
    }
    if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(22.dp))
}

@Composable
internal fun VoiceControls(
    state: IntentUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val router = remember { Router(context) }
    val prefs = remember { context.getSharedPreferences("voice", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var wakeJob by remember { mutableStateOf<Job?>(null) }
    val offline = LocalAgent.installed(context) && prefs.getBoolean("offline", true)
    val connected = !offline && router.enabled
    var localCapture by remember { mutableStateOf(false) }
    var localReady by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf("") }
    var resumed by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var capturing by rememberSaveable { mutableStateOf(false) }
    var request by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<AgentCommand?>(null) }
    var notice by remember { mutableStateOf("") }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        capturing = false
        val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (result.resultCode == Activity.RESULT_OK && !words.isNullOrBlank() && WakeWord.unlocked(context)) {
            onQueryChange(words)
            request = words
        } else notice = "No command captured. Try again or type."
    }

    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) localCapture = true else notice = "Allow microphone access or type instead."
    }
    LaunchedEffect(localCapture, resumed) {
        if (!localCapture || !resumed) return@LaunchedEffect
        val main = this
        try {
            val words = withContext(Dispatchers.IO) {
                WakeWord.install(context) { isActive }
                WakeWord.command(context, { isActive }) { main.launch { localReady = true } }
            }
            if (words.isNullOrBlank()) notice = "No speech captured. Try again or type."
            else {
                onQueryChange(words)
                request = words
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = "Offline speech unavailable. Try typing."
        } catch (_: LinkageError) {
            notice = "Speech engine unavailable. Try typing."
        } finally {
            localCapture = false
            localReady = false
        }
    }

    fun speak() {
        if (capturing || !resumed || !WakeWord.unlocked(context)) return
        keyboard?.hide()
        notice = ""
        if (offline) {
            if (WakeWord.permitted(context)) localCapture = true
            else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        capturing = true
        try {
            voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "What’s your intention?")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
        } catch (_: RuntimeException) {
            capturing = false
            notice = "Speech service unavailable. Type your command instead."
        }
    }

    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false; localCapture = false }
    }
    val wake = !LocalInspectionMode.current && resumed && !capturing && !localCapture && request == null &&
        preview == null && state.query.isBlank() && state.feedback == null &&
        prefs.getBoolean("wake", false) && WakeWord.permitted(context) && WakeWord.installed(context)
    LaunchedEffect(wake) {
        if (!wake) return@LaunchedEffect
        wakeJob = coroutineContext.job
        try {
            val main = this
            val detected = withContext(Dispatchers.IO) {
                WakeWord.awaitPhrase(context, { isActive }, { main.launch { listening = true } })
            }
            if (detected && resumed) speak()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = "Wake word unavailable. Tap to speak."
        } catch (_: LinkageError) {
            notice = "This phone cannot load the wake model. Tap to speak."
        } finally { listening = false }
    }

    LaunchedEffect(request) {
        val original = request ?: return@LaunchedEffect
        try {
            // Route messaging locally before any model can see or rewrite the recipient or body.
            if (MessageParser.parse(original) != null) {
                onSubmit()
                return@LaunchedEffect
            }
            source = ""
            preview = when {
                offline -> {
                    val start = android.os.SystemClock.elapsedRealtime()
                    val suggestion = withContext(Dispatchers.IO) {
                        try {
                            LocalAgent.suggest(context, original)
                        } catch (_: Exception) { null }
                        catch (_: LinkageError) { null }
                    }
                    val duration = android.os.SystemClock.elapsedRealtime() - start
                    source = if (suggestion == null) "Local rules · offline" else "FunctionGemma · $duration ms"
                    suggestion ?: LocalSuggestion.fallback(original)
                }
                connected -> withContext(Dispatchers.IO) { router.plan(original) }
                else -> CommandProtocol.local(original)
            }
            val generated = preview as? AgentCommand.Launcher
            if (generated != null && MessageParser.parse(generated.query) != null) preview = null
            if (preview == null) notice = "No supported action found. Try a single command."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = if (offline) "Unable to interpret this command offline. Try typing a shorter request."
                else "OpenRouter unavailable. Check the key or use Continue for local commands."
        } finally { request = null }
    }

    LaunchedEffect(state.query, state.feedback) {
        if (state.feedback != null || (request != null && request != state.query)) {
            request = null
            preview = null
        }
    }

    val label = when {
        localCapture && !localReady -> "Preparing microphone…"
        localCapture -> "Listening… Tap to stop"
        capturing -> "Listening…"
        request != null -> "Planning…"
        listening -> "Say “Hey Intent” or tap to speak"
        offline -> "Tap to speak · Offline"
        else -> "Tap to speak"
    }
    Button(
        enabled = !capturing && request == null,
        onClick = {
            if (localCapture) {
                localCapture = false
                return@Button
            }
            // Let the local recorder release the microphone before starting the speech activity.
            scope.launch {
                wakeJob?.cancelAndJoin()
                speak()
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        AnimatedContent(label, label = "Voice state") { Text(it) }
    }
    if (state.query.isNotBlank()) {
        TextButton(
            onClick = { keyboard?.hide(); notice = ""; request = state.query },
            enabled = request == null && !capturing && !localCapture,
        ) { Text(if (MessageParser.parse(state.query) != null) "Review message" else if (connected) "Ask agent" else "Preview local command") }
    }
    if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.bodySmall)
    preview?.let { command ->
        val access = PhoneActions.needsAccess(context, command)
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("Review action") },
            text = {
                Text((if (source.isBlank()) "" else "$source\n\n") + "Request: ${state.query}\n\n" + PhoneActions.describe(command) + if (access)
                    "\n\nAllow Modify system settings in Android, then repeat the command." else "")
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    preview = null
                    if (!WakeWord.unlocked(context)) return@TextButton
                    if (command is AgentCommand.Launcher) {
                        onQueryChange(command.query)
                        onSubmit()
                    } else {
                        notice = try { PhoneActions.apply(context, command) }
                            catch (_: Exception) { "Android could not complete this action. Check Settings." }
                        onQueryChange("")
                    }
                }) { Text(if (access) "Open permissions" else "Confirm") }
            },
        )
    }
}
