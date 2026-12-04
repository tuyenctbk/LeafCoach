package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.analytics.ActivePromptUi
import com.example.analytics.PromptType
import com.example.analytics.PromptUserAction

@Composable
fun EngagementPromptDialog(
    prompt: ActivePromptUi,
    isActiveSupporter: Boolean = false,
    onOpenPayPal: (String) -> Unit = {},
    onCopyDonationLink: (String, String) -> Unit = { _, _ -> },
    onShareDonationLink: (String) -> Unit = {},
    onOpenKofi: (String) -> Unit = {},
    onActivateSupporter: (String) -> Unit = {},
    onAction: (PromptType, PromptUserAction) -> Unit
) {
    if (prompt.type == PromptType.DONATE_APP) {
        DonationDialog(
            isActiveSupporter = isActiveSupporter,
            triggerReason = prompt.triggerReason,
            onOpenPayPal = onOpenPayPal,
            onCopyLink = onCopyDonationLink,
            onShareLink = onShareDonationLink,
            onOpenKofi = onOpenKofi,
            onActivateSupporter = onActivateSupporter,
            onDismissAction = { action -> onAction(PromptType.DONATE_APP, action) }
        )
        return
    }

    val (icon, headline, body, primaryLabel, optOutLabel) = when (prompt.type) {
        PromptType.UPDATE_APP -> PromptCopy(
            icon = Icons.Filled.SystemUpdate,
            headline = stringResource(
                R.string.prompt_update_title,
                prompt.availableVersionName ?: stringResource(R.string.action_updates)
            ),
            body = prompt.updateNotes.ifBlank { stringResource(R.string.prompt_update_body) },
            primaryLabel = stringResource(R.string.prompt_update_btn),
            optOutLabel = stringResource(R.string.prompt_skip_version)
        )
        PromptType.RATE_APP, PromptType.DONATE_APP -> PromptCopy(
            icon = Icons.Filled.StarRate,
            headline = stringResource(R.string.prompt_rate_title),
            body = stringResource(R.string.prompt_rate_body),
            primaryLabel = stringResource(R.string.prompt_rate_btn),
            optOutLabel = stringResource(R.string.action_dont_ask_again)
        )
        PromptType.SHARE_APP -> PromptCopy(
            icon = Icons.Filled.Share,
            headline = stringResource(R.string.prompt_share_title),
            body = stringResource(R.string.prompt_share_body),
            primaryLabel = stringResource(R.string.prompt_share_btn),
            optOutLabel = stringResource(R.string.action_dont_ask_again)
        )
    }

    Dialog(
        onDismissRequest = { onAction(prompt.type, PromptUserAction.SNOOZED) }
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("engagement_prompt_dialog_${prompt.type.name.lowercase()}")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(22.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = headline,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = { onAction(prompt.type, PromptUserAction.ACCEPTED) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("prompt_accept_button")
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(primaryLabel)
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAction(prompt.type, PromptUserAction.SNOOZED) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("prompt_snooze_button")
                    ) {
                        Text(stringResource(R.string.action_not_now))
                    }
                    TextButton(
                        onClick = { onAction(prompt.type, PromptUserAction.OPT_OUT) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("prompt_opt_out_button")
                    ) {
                        Text(optOutLabel, maxLines = 1)
                    }
                }
            }
        }
    }
}

private data class PromptCopy(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val headline: String,
    val body: String,
    val primaryLabel: String,
    val optOutLabel: String
)
