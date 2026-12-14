package com.intentlauncher.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.intentlauncher.app.apps.InstalledApp
import com.intentlauncher.app.ui.Feedback
import com.intentlauncher.app.ui.FeedbackTone

/**
 * Shows the outcome of the last intention plus recovery options, so an unknown
 * request never leaves the user stuck.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackPanel(
    feedback: Feedback,
    nearbyApps: List<InstalledApp>,
    onSearchInstead: () -> Unit,
    onNearbyAppClick: (InstalledApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = when (feedback.tone) {
        FeedbackTone.SUCCESS -> MaterialTheme.colorScheme.primary
        FeedbackTone.ERROR -> MaterialTheme.colorScheme.error
        FeedbackTone.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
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

        if (feedback.offerSearch) {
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
        }

        if (nearbyApps.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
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
                    SuggestionChip(text = app.label, onClick = { onNearbyAppClick(app) })
                }
            }
        }
    }
}
