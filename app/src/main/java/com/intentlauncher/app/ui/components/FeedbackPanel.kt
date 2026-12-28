package com.intentlauncher.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.intentlauncher.app.action.ActionId
import com.intentlauncher.app.apps.AppCandidate
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.calculator.CalculationResult
import com.intentlauncher.app.calculator.CopyStep
import com.intentlauncher.app.ui.ConfirmationDetails
import com.intentlauncher.app.ui.Feedback
import com.intentlauncher.app.ui.FeedbackTone

/**
 * Shows the outcome of the last intention plus recovery options, so an unknown
 * request never leaves the user stuck.
 *
 * Ambiguous matches render a compact selection list instead of guessing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackPanel(
    feedback: Feedback,
    nearbyApps: List<InstalledApp>,
    onSearchInstead: () -> Unit,
    onOpenPlayStore: () -> Unit,
    onNearbyAppClick: (InstalledApp) -> Unit,
    onCandidateSelected: (InstalledApp) -> Unit,
    modifier: Modifier = Modifier,
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
) {
    val tint = when (feedback.tone) {
        FeedbackTone.SUCCESS -> MaterialTheme.colorScheme.primary
        FeedbackTone.ERROR -> MaterialTheme.colorScheme.error
        FeedbackTone.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val calculation = feedback.calculation
        if (calculation != null) {
            CalculationResultCard(calculation = calculation)
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = tint.copy(alpha = 0.07f),
                border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(tint)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = feedback.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                    )
                }
            }
        }

        if (feedback.candidates.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                feedback.candidates.take(MAX_CANDIDATES).forEach { candidate ->
                    CandidateRow(
                        candidate = candidate,
                        onClick = { onCandidateSelected(candidate.app) },
                    )
                }
            }
        }

        val confirmation = feedback.confirmation
        if (confirmation != null) {
            Spacer(Modifier.height(12.dp))
            ConfirmationCard(
                confirmation = confirmation,
                onConfirm = onConfirmAction,
                onCancel = onCancelAction,
            )
        }

        if (feedback.offerPlayStore || feedback.offerSearch) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (feedback.offerPlayStore) {
                    RecoveryButton(
                        text = "Get it on Play Store",
                        onClick = onOpenPlayStore,
                    )
                }
                if (feedback.offerSearch) {
                    if (feedback.offerPlayStore) {
                        TextButton(
                            onClick = onSearchInstead,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Search Google instead",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        RecoveryButton(
                            text = "Search Google instead",
                            onClick = onSearchInstead,
                        )
                    }
                }
            }
        }

        if (nearbyApps.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "DID YOU MEAN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                nearbyApps.forEach { app ->
                    SuggestionChip(
                        text = app.label,
                        onClick = { onNearbyAppClick(app) },
                        leadingIcon = { AppIcon(app.packageName, app.label, size = 18.dp) },
                    )
                }
            }
        }
    }
}

/**
 * Explicit preview before a note or reminder leaves the launcher. Content is
 * shown only here, never stored, and nothing is handed off until confirmation.
 */
@Composable
private fun ConfirmationCard(
    confirmation: ConfirmationDetails,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, primary.copy(alpha = 0.30f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            val isNote = confirmation.actionId == ActionId.CREATE_NOTE
            Text(
                text = if (isNote) "NOTE PREVIEW" else "REMINDER DETAILS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(8.dp))

            if (isNote) {
                if (!confirmation.title.isNullOrBlank()) {
                    Text(
                        text = confirmation.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (!confirmation.body.isNullOrBlank()) {
                    Text(
                        text = confirmation.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                    )
                }
            } else {
                if (!confirmation.reminderTitle.isNullOrBlank()) {
                    Text(
                        text = confirmation.reminderTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    text = "When: ${confirmation.reminderTime ?: "No time set"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Confirm the time in your reminders app if needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = confirmation.confirmLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Compact, copyable result surface for built-in actions such as the calculator. */
@Composable
private fun CalculationResultCard(
    calculation: CalculationResult,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var copied by remember(calculation) { mutableStateOf<Boolean?>(null) }
    val primary = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = primary.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, primary.copy(alpha = 0.34f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = calculation.expression,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = calculation.headline,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (calculation.lines.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    calculation.lines.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = line.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = line.value,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            calculation.note?.let { note ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))
            if (copied == false) {
                Text("Calculated, but could not copy. Tap to retry.", color = MaterialTheme.colorScheme.error)
            }
            TextButton(
                onClick = {
                    copied = try {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("Intent Launcher result", calculation.clipboardText),
                        )
                        clipboard != null
                    } catch (_: RuntimeException) {
                        false
                    }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = when {
                        copied == true -> "Copied"
                        calculation.copyStep == CopyStep.TOTAL -> "Copy total (${calculation.plainTotal})"
                        else -> "Copy result"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = primary,
                )
            }
        }
    }
}

/** One tappable row in the "which app did you mean?" list. */
@Composable
private fun CandidateRow(
    candidate: AppCandidate,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                packageName = candidate.app.packageName,
                label = candidate.app.label,
                size = 30.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = candidate.app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Open",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Tonal recovery action: clearly tappable without competing with "Continue". */
@Composable
private fun RecoveryButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            contentColor = MaterialTheme.colorScheme.primary,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

private const val MAX_CANDIDATES = 6
