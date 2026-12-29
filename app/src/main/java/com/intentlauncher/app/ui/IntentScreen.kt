package com.intentlauncher.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.intentlauncher.app.intent.ContactCall
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.intentlauncher.app.ui.theme.glass
import com.intentlauncher.app.ui.theme.slateBackground
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ActionKind
import com.intentlauncher.app.memory.ActionRecord
import com.intentlauncher.app.ui.components.AppIcon
import com.intentlauncher.app.ui.components.FeedbackPanel
import com.intentlauncher.app.ui.components.SuggestionChip
import com.intentlauncher.app.ui.theme.IntentLauncherTheme
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalFocusManager

/**
 * The entire first screen: two live widgets, one question, one input, one action, plus
 * compact recent/frequent shortcuts once the optional memory is enabled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntentScreen(
    state: IntentUiState,
    isDefaultLauncher: Boolean,
    roleNotice: String?,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onSuggestionClick: (Suggestion) -> Unit,
    onRecentActionClick: (ActionRecord) -> Unit,
    onCandidateSelected: (InstalledApp) -> Unit,
    onNearbyAppClick: (InstalledApp) -> Unit,
    onSearchInstead: () -> Unit,
    onOpenPlayStore: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onMemoryToggle: (Boolean) -> Unit,
    onClearRecent: () -> Unit,
    onClearAll: () -> Unit,
    onSetDefaultClick: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onDismissRoleNotice: () -> Unit,
    onConfirmMessage: (com.intentlauncher.app.intent.MessageDraft) -> Unit = {},
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
) {
    state.feedback?.messageRequest?.let { request ->
        key(request, state.focusRequest) {
            MessageDialog(request, onConfirmMessage, onCancelAction)
        }
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val focus = LocalFocusManager.current
    // Only an explicit text prefill should bring up the keyboard on Home.
    LaunchedEffect(state.focusRequest, state.settingsOpen) {
        if (!state.settingsOpen && state.focusRequest > 0 && state.query.isNotBlank()) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            focus.clearFocus()
            keyboard?.hide()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .slateBackground(),
    ) {
        if (state.settingsOpen) {
            SettingsScreen(
                state = state,
                onMemoryToggle = onMemoryToggle,
                onClearRecent = onClearRecent,
                onClearAll = onClearAll,
                onDone = onCloseSettings,
            )
        } else {
            var callAlias by remember(state.focusRequest) { mutableStateOf<String?>(null) }
            callAlias?.let { alias ->
                key(alias) {
                    ContactCallDialog(alias, dismiss = { callAlias = null; onQueryChange("") })
                }
            }
            val submitIntention = {
                // The IME action and keyboard Enter both submit; hide the
                // keyboard so feedback and candidates are not covered.
                keyboard?.hide()
                if (ContactCall.handles(state.query)) {
                    callAlias = ContactCall.alias(state.query).orEmpty()
                } else onSubmit()
            }
            val suggestionClick: (Suggestion) -> Unit = { suggestion ->
                // "Search Google" needs the keyboard; taps that execute
                // immediately should not leave it covering failure feedback.
                if (!suggestion.prefillOnly) keyboard?.hide()
                onSuggestionClick(suggestion)
            }
            val recentClick: (ActionRecord) -> Unit = { record ->
                if (record.destination.kind != ActionKind.WEB_SEARCH) keyboard?.hide()
                onRecentActionClick(record)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .imePadding(),
            ) {
                // Use display orientation rather than post-IME constraints so a
                // short portrait screen does not flip to two panes when the
                // keyboard opens.
                if (isLandscape) {
                    // Landscape: keep the question and the results/suggestions
                    // side by side so both stay usable above the keyboard.
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 16.dp),
                        ) {
                            HeaderRow(
                                showSetup = !isDefaultLauncher,
                                onSetDefaultClick = onSetDefaultClick,
                                onOpenSettings = onOpenSettings,
                            )

                            AnimatedVisibility(visible = roleNotice != null) {
                                RoleNotice(
                                    text = roleNotice.orEmpty(),
                                    onOpenSettings = onOpenHomeSettings,
                                    onDismiss = onDismissRoleNotice,
                                )
                            }

                            Spacer(Modifier.height(24.dp))

                            QuestionSection(
                                state = state,
                                onQueryChange = onQueryChange,
                                onSubmit = submitIntention,
                                focusRequester = focusRequester,
                                compact = true,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 16.dp),
                        ) {
                            FeedbackSection(
                                state = state,
                                compact = true,
                                onSearchInstead = onSearchInstead,
                                onOpenPlayStore = onOpenPlayStore,
                                onNearbyAppClick = onNearbyAppClick,
                                onCandidateSelected = onCandidateSelected,
                                onConfirmAction = {
                                    keyboard?.hide()
                                    onConfirmAction()
                                },
                                onCancelAction = {
                                    keyboard?.hide()
                                    onCancelAction()
                                },
                            )

                            Spacer(Modifier.height(12.dp))
                            HomeWidgets()
                            ShortcutsAndSuggestions(
                                state = state,
                                compact = true,
                                onRecentActionClick = recentClick,
                                onSuggestionClick = suggestionClick,
                            )
                        }
                    }
                } else {
                    // Portrait keeps both widgets above the prompt.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp),
                    ) {
                        Spacer(Modifier.height(4.dp))

                        HeaderRow(
                            showSetup = !isDefaultLauncher,
                            onSetDefaultClick = onSetDefaultClick,
                            onOpenSettings = onOpenSettings,
                        )

                        AnimatedVisibility(visible = roleNotice != null) {
                            RoleNotice(
                                text = roleNotice.orEmpty(),
                                onOpenSettings = onOpenHomeSettings,
                                onDismiss = onDismissRoleNotice,
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        HomeWidgets()
                        Spacer(Modifier.height(24.dp))

                        QuestionSection(
                            state = state,
                            onQueryChange = onQueryChange,
                            onSubmit = submitIntention,
                            focusRequester = focusRequester,
                            compact = false,
                        )

                        FeedbackSection(
                            state = state,
                            compact = false,
                            onSearchInstead = onSearchInstead,
                            onOpenPlayStore = onOpenPlayStore,
                            onNearbyAppClick = onNearbyAppClick,
                            onCandidateSelected = onCandidateSelected,
                            onConfirmAction = {
                                keyboard?.hide()
                                onConfirmAction()
                            },
                            onCancelAction = {
                                keyboard?.hide()
                                onCancelAction()
                            },
                        )

                        ShortcutsAndSuggestions(
                            state = state,
                            compact = false,
                            onRecentActionClick = recentClick,
                            onSuggestionClick = suggestionClick,
                        )

                        Spacer(Modifier.height(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionSection(
    state: IntentUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    focusRequester: FocusRequester,
    compact: Boolean,
) {
    Text(
        text = "What's your intention?",
        style = if (compact) {
            MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp, lineHeight = 33.sp)
        } else {
            MaterialTheme.typography.displaySmall
        },
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(Modifier.height(6.dp))

    Text(
        text = "What did you unlock your phone to do?",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(if (compact) 14.dp else 18.dp))

    key(state.focusRequest) {
        VoiceControls(state, onQueryChange, onSubmit)
    }
    Spacer(Modifier.height(12.dp))

    IntentionField(
        value = state.query,
        onValueChange = onQueryChange,
        onSubmit = onSubmit,
        focusRequester = focusRequester,
    )

    Spacer(Modifier.height(14.dp))

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.97f else 1f, tween(150), label = "Submit press")
    val fill by animateColorAsState(
        if (state.query.isBlank()) Color.Transparent else MaterialTheme.colorScheme.primary,
        tween(220),
        label = "Submit fill",
    )
    Button(
        onClick = onSubmit,
        interactionSource = interaction,
        enabled = state.query.isNotBlank(),
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 52.dp else 56.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .glass(CircleShape),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = fill,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = fill,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 24.dp),
    ) {
        Text(
            text = "Continue",
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
        )
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun FeedbackSection(
    state: IntentUiState,
    compact: Boolean,
    onSearchInstead: () -> Unit,
    onOpenPlayStore: () -> Unit,
    onNearbyAppClick: (InstalledApp) -> Unit,
    onCandidateSelected: (InstalledApp) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
) {
    AnimatedVisibility(
        visible = state.feedback != null && state.feedback.messageRequest == null,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        val feedback = state.feedback
        if (feedback != null) {
            val result = remember { BringIntoViewRequester() }
            LaunchedEffect(feedback) { result.bringIntoView() }
            FeedbackPanel(
                feedback = feedback,
                nearbyApps = state.nearbyApps,
                onSearchInstead = onSearchInstead,
                onOpenPlayStore = onOpenPlayStore,
                onNearbyAppClick = onNearbyAppClick,
                onCandidateSelected = onCandidateSelected,
                onConfirmAction = onConfirmAction,
                onCancelAction = onCancelAction,
                modifier = Modifier.bringIntoViewRequester(result).padding(top = if (compact) 0.dp else 18.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutsAndSuggestions(
    state: IntentUiState,
    compact: Boolean,
    onRecentActionClick: (ActionRecord) -> Unit,
    onSuggestionClick: (Suggestion) -> Unit,
) {
    if (state.memoryEnabled && state.recentActions.isNotEmpty()) {
        Spacer(Modifier.height(if (compact) 18.dp else 26.dp))
        SectionLabel("RECENT")
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.recentActions.forEach { record ->
                ActionShortcutChip(
                    record = record,
                    onClick = { onRecentActionClick(record) },
                )
            }
        }
    }

    Spacer(Modifier.height(if (compact) 22.dp else 28.dp))

    SectionLabel("SUGGESTED")
    Spacer(Modifier.height(10.dp))

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.suggestions.forEach { suggestion ->
            SuggestionChip(
                text = suggestion.label,
                onClick = { onSuggestionClick(suggestion) },
                leadingIcon = suggestion.iconPackage?.let { packageName ->
                    {
                        AppIcon(
                            packageName = packageName,
                            label = suggestion.label,
                            size = 18.dp,
                        )
                    }
                },
            )
        }
    }

    if (state.memoryEnabled && state.frequentActions.isNotEmpty()) {
        Spacer(Modifier.height(if (compact) 18.dp else 26.dp))
        SectionLabel("FREQUENT")
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.frequentActions.forEach { record ->
                ActionShortcutChip(
                    record = record,
                    onClick = { onRecentActionClick(record) },
                )
            }
        }
    }

    Spacer(Modifier.height(if (compact) 24.dp else 36.dp))

    Text(
        text = "Voice and OpenRouter preferences are in Settings.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
    )
}

@Composable
private fun HeaderRow(
    showSetup: Boolean,
    onSetDefaultClick: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showSetup) {
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSetDefaultClick),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = "Set as Home app",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.weight(1f))

        TextButton(
            onClick = onOpenSettings,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
    )
}

@Composable
private fun ActionShortcutChip(
    record: ActionRecord,
    onClick: () -> Unit,
) {
    val destination = record.destination
    SuggestionChip(
        text = destination.label,
        onClick = onClick,
        leadingIcon = {
            AppIcon(
                packageName = destination.id.takeIf { destination.kind == ActionKind.APP },
                label = destination.label,
                size = 18.dp,
            )
        },
    )
}

@Composable
private fun RoleNotice(
    text: String,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onOpenSettings,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Open settings",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun IntentionField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }

    // Keep the field in sync with external changes (chip prefill, Home reset,
    // clearing after success). Programmatic updates place the caret at the end,
    // so tapping "Search Google" and typing continues the query instead of
    // prepending to it.
    LaunchedEffect(value) {
        if (fieldValue.text != value) {
            fieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }

    val borderColor by animateColorAsState(
        targetValue = if (focused) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.outline
        },
        label = "intentionFieldBorder",
    )

    Surface(
        modifier = modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), borderColor),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
    ) {
        Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            BasicTextField(
                value = fieldValue,
                onValueChange = { updated ->
                    fieldValue = updated
                    if (updated.text != value) onValueChange(updated.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        // Enter submits; Shift+Enter is still a newline.
                        val enter = event.key == Key.Enter || event.key == Key.NumPadEnter
                        if (event.type == KeyEventType.KeyDown && enter && !event.isShiftPressed) {
                            onSubmit()
                            true
                        } else {
                            false
                        }
                    },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                // Single line: the IME action (and Enter) always submits the
                // intention instead of inserting a newline.
                singleLine = true,
                decorationBox = { innerTextField ->
                    Box {
                        if (fieldValue.text.isEmpty()) {
                            Text(
                                text = "e.g. Open YouTube",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A131F)
@Composable
private fun IntentScreenPreview() {
    val recent = listOf(
        ActionRecord(
            destination = ActionDestination(ActionKind.APP, "com.google.android.youtube", "YouTube"),
            lastUsedAt = 3L,
            count = 4,
        ),
        ActionRecord(
            destination = ActionDestination(
                kind = ActionKind.WEB_SEARCH,
                id = "google_search",
                label = "Google Search",
            ),
            lastUsedAt = 2L,
            count = 1,
        ),
    )
    IntentLauncherTheme {
        IntentScreen(
            state = IntentUiState(
                query = "",
                recentActions = recent,
                memoryEnabled = true,
                hasStoredHistory = true,
            ),
            isDefaultLauncher = true,
            roleNotice = null,
            onQueryChange = {},
            onSubmit = {},
            onSuggestionClick = {},
            onRecentActionClick = {},
            onCandidateSelected = {},
            onNearbyAppClick = {},
            onSearchInstead = {},
            onOpenPlayStore = {},
            onOpenSettings = {},
            onCloseSettings = {},
            onMemoryToggle = {},
            onClearRecent = {},
            onClearAll = {},
            onSetDefaultClick = {},
            onOpenHomeSettings = {},
            onDismissRoleNotice = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A131F)
@Composable
private fun IntentScreenAmbiguousPreview() {
    val candidates = listOf(
        AppCandidate(
            app = InstalledApp("com.google.android.apps.youtube.music", "YouTube Music"),
            score = 580,
            kind = com.intentlauncher.app.apps.MatchKind.TOKEN,
            matchedTerm = "music",
        ),
        AppCandidate(
            app = InstalledApp("com.voxtrona.music", "Music"),
            score = 900,
            kind = com.intentlauncher.app.apps.MatchKind.EXACT_LABEL,
            matchedTerm = "music",
        ),
    )
    IntentLauncherTheme {
        IntentScreen(
            state = IntentUiState(
                query = "open music",
                feedback = Feedback(
                    message = "More than one app matches \"music\". Which one did you mean?",
                    tone = FeedbackTone.INFO,
                    searchQuery = "music",
                    candidates = candidates,
                ),
            ),
            isDefaultLauncher = true,
            roleNotice = null,
            onQueryChange = {},
            onSubmit = {},
            onSuggestionClick = {},
            onRecentActionClick = {},
            onCandidateSelected = {},
            onNearbyAppClick = {},
            onSearchInstead = {},
            onOpenPlayStore = {},
            onOpenSettings = {},
            onCloseSettings = {},
            onMemoryToggle = {},
            onClearRecent = {},
            onClearAll = {},
            onSetDefaultClick = {},
            onOpenHomeSettings = {},
            onDismissRoleNotice = {},
        )
    }
}
