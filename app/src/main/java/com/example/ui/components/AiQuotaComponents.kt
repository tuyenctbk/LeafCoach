package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.AiTierUsed
import com.example.data.AiQuotaManager
import com.example.data.AiQuotaSnapshot
import com.example.data.local.PendingTriageDraftEntity
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusWatch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiTierBadgeChip(
    tier: AiTierUsed,
    modifier: Modifier = Modifier
) {
    val accent = when (tier) {
        AiTierUsed.PRIMARY_CLOUD -> MaterialTheme.colorScheme.primary
        AiTierUsed.ECO_LITE_CLOUD -> StatusThriving
        AiTierUsed.BYOK_CLOUD -> MaterialTheme.colorScheme.tertiary
        AiTierUsed.LOCAL_OFFLINE_ENGINE -> MaterialTheme.colorScheme.secondary
    }
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = when (tier) {
                    AiTierUsed.LOCAL_OFFLINE_ENGINE -> Icons.Filled.OfflineBolt
                    AiTierUsed.ECO_LITE_CLOUD -> Icons.Filled.Bolt
                    AiTierUsed.BYOK_CLOUD -> Icons.Filled.Key
                    AiTierUsed.PRIMARY_CLOUD -> Icons.Filled.AutoAwesome
                },
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = tier.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
    }
}

/**
 * Stage 1 Soft Nudge Banner shown when >= 80% of daily free Vision quota is consumed.
 */
@Composable
fun SoftQuotaNudgeBanner(
    quota: AiQuotaSnapshot,
    resetCountdown: String,
    onEnableEcoLite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StatusWatch.copy(alpha = 0.12f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, StatusWatch.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth().testTag("soft_quota_nudge_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Filled.Bolt,
                contentDescription = null,
                tint = StatusWatch,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.quota_nudge_title, quota.visionRemaining, quota.totalVisionAllowance),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.quota_nudge_sub, resetCountdown),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!quota.ecoLiteMode) {
                TextButton(
                    onClick = onEnableEcoLite,
                    modifier = Modifier.testTag("nudge_enable_eco_lite")
                ) {
                    Text(stringResource(R.string.quota_eco_short))
                }
            }
        }
    }
}

/**
 * Stage 2 Smart Quota Recovery Card — never shows a raw error dead-end.
 * Displays Personal Value Receipt, countdown, +2 Grace Scans, Eco Lite retry,
 * 0-credit Offline Rule Triage, and Draft Queuing.
 */
@Composable
fun SmartQuotaRecoveryCard(
    quota: AiQuotaSnapshot,
    resetCountdown: String,
    message: String,
    isRateLimit: Boolean,
    hasLeafPhoto: Boolean,
    onClaimGrace: () -> Unit,
    onRetryEcoLite: () -> Unit,
    onRunOfflineTriage: () -> Unit,
    onQueueDraft: () -> Unit,
    onOpenQuotaSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalValueActions = quota.lifetimeTriages + quota.lifetimeSnapAdds +
        quota.lifetimeRecoveryChecks + quota.lifetimeChats

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, StatusWatch.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth().testTag("smart_quota_recovery_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = StatusWatch.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = StatusWatch,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRateLimit) stringResource(R.string.quota_busy_title) else stringResource(R.string.quota_reached_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.quota_reset_zero_loss, resetCountdown),
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusWatch
                    )
                }
            }

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Personal Value Receipt
            if (totalValueActions > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.quota_impact_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(
                                R.string.quota_lifetime,
                                quota.lifetimeTriages,
                                quota.lifetimeSnapAdds,
                                quota.lifetimeRecoveryChecks,
                                quota.lifetimeChats
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // Action 1: Claim Daily Grace Bonus (+2 scans)
            if (!quota.graceClaimedToday && !isRateLimit) {
                Button(
                    onClick = onClaimGrace,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("claim_grace_credits_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.quota_unlock_grace, AiQuotaManager.GRACE_VISION_BONUS))
                }
            }

            // Action 2: Retry with Eco Lite if rate-limited or grace was unlocked
            if (isRateLimit || quota.visionRemaining > 0) {
                Button(
                    onClick = onRetryEcoLite,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("retry_eco_lite_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.quota_retry_eco))
                }
            }

            // Action 3: Instant Tier-3 Zero-Cost Offline Rule Triage
            OutlinedButton(
                onClick = onRunOfflineTriage,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("run_offline_triage_button")
            ) {
                Icon(Icons.Filled.OfflineBolt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.btn_offline_triage))
            }

            // Action 4: Queue photo + soil context locally for reset
            if (hasLeafPhoto) {
                OutlinedButton(
                    onClick = onQueueDraft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("queue_draft_button")
                ) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.quota_queue_btn))
                }
            }

            TextButton(
                onClick = onOpenQuotaSettings,
                modifier = Modifier.align(Alignment.End).testTag("open_quota_byok_settings")
            ) {
                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.quota_byok_settings))
            }
        }
    }
}

@Composable
fun QueuedDraftsCard(
    drafts: List<PendingTriageDraftEntity>,
    onLoadDraft: (PendingTriageDraftEntity) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth().testTag("queued_drafts_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.BookmarkAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.drafts_title, drafts.size), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.drafts_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            drafts.forEach { draft ->
                val dateLabel = remember(draft.createdAt) {
                    SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(draft.createdAt))
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = draft.leafPhotoUri,
                            contentDescription = draft.plantName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(draft.plantName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "$dateLabel · ${draft.soilState.replace('_', ' ')}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onLoadDraft(draft) },
                            modifier = Modifier.testTag("load_draft_${draft.id}")
                        ) {
                            Text(stringResource(R.string.action_load))
                        }
                        IconButton(
                            onClick = { onDeleteDraft(draft.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.action_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tools screen AI Quota Dashboard, Eco Lite Toggle, Grace Credits, & Optional BYOK Pass-Through.
 */
@Composable
fun AiQuotaAndByokCard(
    quota: AiQuotaSnapshot,
    resetCountdown: String,
    onToggleEcoLite: (Boolean) -> Unit,
    onClaimGrace: () -> Unit,
    onSaveByokKey: (String) -> Unit,
    onToggleByok: (Boolean) -> Unit,
    onClearByokKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showByokSection by remember { mutableStateOf(quota.hasByokKey) }
    var keyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth().testTag("ai_quota_byok_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(stringResource(R.string.quota_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (quota.isUsingByok) {
                                stringResource(R.string.quota_byok_sub)
                            } else {
                                stringResource(R.string.quota_free_sub, resetCountdown)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                AiTierBadgeChip(
                    tier = when {
                        quota.isUsingByok -> AiTierUsed.BYOK_CLOUD
                        quota.shouldPreferEcoLite -> AiTierUsed.ECO_LITE_CLOUD
                        else -> AiTierUsed.PRIMARY_CLOUD
                    }
                )
            }

            if (!quota.isUsingByok) {
                val animatedVisionProgress by animateFloatAsState(
                    targetValue = quota.visionUsageFraction,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
                    label = "vision_quota_progress"
                )
                val animatedChatProgress by animateFloatAsState(
                    targetValue = quota.chatUsageFraction,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
                    label = "chat_quota_progress"
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.quota_vision_label), style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${quota.visionUsed}/${quota.totalVisionAllowance}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (quota.isVisionExhausted) StatusWatch else MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedVisionProgress },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        drawStopIndicator = {},
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.quota_chat_label), style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${quota.chatUsed}/${quota.totalChatAllowance}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedChatProgress },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        drawStopIndicator = {},
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                    )
                }
            }

            // Eco Lite Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.quota_eco_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(R.string.quota_eco_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = quota.ecoLiteMode,
                    onCheckedChange = onToggleEcoLite,
                    modifier = Modifier.testTag("tools_eco_lite_switch")
                )
            }

            if (!quota.isUsingByok && !quota.graceClaimedToday) {
                OutlinedButton(
                    onClick = onClaimGrace,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tools_claim_grace_button")
                ) {
                    Icon(Icons.Filled.Eco, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.quota_grace_btn,
                            AiQuotaManager.GRACE_VISION_BONUS,
                            AiQuotaManager.GRACE_CHAT_BONUS
                        )
                    )
                }
            }

            // Personal Value Receipt Strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        R.string.quota_lifetime,
                        quota.lifetimeTriages,
                        quota.lifetimeSnapAdds,
                        quota.lifetimeRecoveryChecks,
                        quota.lifetimeChats
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Optional Power-User BYOK Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.quota_byok_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(R.string.quota_byok_sub_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { showByokSection = !showByokSection },
                    modifier = Modifier.testTag("toggle_byok_section_button")
                ) {
                    Text(if (showByokSection) stringResource(R.string.action_hide) else stringResource(R.string.action_setup))
                }
            }

            AnimatedVisibility(visible = showByokSection) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (quota.hasByokKey) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.quota_byok_use), style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = quota.byokEnabled,
                                onCheckedChange = onToggleByok,
                                modifier = Modifier.testTag("tools_byok_active_switch")
                            )
                        }
                        OutlinedButton(
                            onClick = onClearByokKey,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.quota_byok_remove))
                        }
                    } else {
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            label = { Text(stringResource(R.string.quota_byok_label)) },
                            placeholder = { Text(stringResource(R.string.quota_byok_hint)) },
                            singleLine = true,
                            visualTransformation = if (showKeyText) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showKeyText = !showKeyText }) {
                                    Icon(
                                        imageVector = if (showKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showKeyText) stringResource(R.string.action_hide) else stringResource(R.string.action_open)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("byok_key_input")
                        )
                        Button(
                            onClick = {
                                if (keyInput.isNotBlank()) {
                                    onSaveByokKey(keyInput)
                                    keyInput = ""
                                }
                            },
                            enabled = keyInput.trim().length >= 10,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_byok_key_button")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.quota_byok_save))
                        }
                    }
                }
            }
        }
    }
}
