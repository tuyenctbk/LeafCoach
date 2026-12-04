package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BotanicalSpecies
import com.example.data.PetSafetyLevel
import com.example.data.local.HealthStatus
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusUrgent
import com.example.ui.theme.StatusWatch
import com.example.ui.theme.WaterBlueAccent

@Composable
fun HealthStatusBadge(
    statusName: String,
    modifier: Modifier = Modifier
) {
    val status = runCatching { HealthStatus.valueOf(statusName) }.getOrDefault(HealthStatus.THRIVING)
    val (bg, fg) = when (status) {
        HealthStatus.THRIVING -> StatusThriving.copy(alpha = 0.14f) to StatusThriving
        HealthStatus.WATCH -> StatusWatch.copy(alpha = 0.16f) to StatusWatch
        HealthStatus.NEEDS_CARE -> StatusUrgent.copy(alpha = 0.14f) to StatusUrgent
    }
    val dotScale = if (status == HealthStatus.NEEDS_CARE) {
        val pulse = rememberInfiniteTransition(label = "urgent_dot")
        pulse.animateFloat(
            initialValue = 0.8f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(780, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_scale"
        ).value
    } else 1f

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(fg)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun PlantAvatarThumbnail(
    photoUri: String?,
    plantName: String,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.size(size)
    ) {
        if (!photoUri.isNullOrBlank()) {
            AsyncImage(
                model = photoUri,
                contentDescription = "Photo of $plantName",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Filled.Eco,
                    contentDescription = plantName,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
    }
}

@Composable
fun CheckBackActionBar(
    plantId: Long,
    onWatered: () -> Unit,
    onStillDamp: () -> Unit,
    onDryEarly: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val waterInteraction = remember { MutableInteractionSource() }
    val dampInteraction = remember { MutableInteractionSource() }
    val dryInteraction = remember { MutableInteractionSource() }
    val waterPressed by waterInteraction.collectIsPressedAsState()
    val dampPressed by dampInteraction.collectIsPressedAsState()
    val dryPressed by dryInteraction.collectIsPressedAsState()

    val waterScale by animateFloatAsState(
        targetValue = if (waterPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "water_btn_scale"
    )
    val dampScale by animateFloatAsState(
        targetValue = if (dampPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "damp_btn_scale"
    )
    val dryScale by animateFloatAsState(
        targetValue = if (dryPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "dry_btn_scale"
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onWatered()
            },
            interactionSource = waterInteraction,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .scale(waterScale)
                .testTag("watered_button_$plantId")
        ) {
            Icon(
                imageVector = Icons.Filled.WaterDrop,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.action_watered_today),
                style = MaterialTheme.typography.labelLarge
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onStillDamp()
                },
                interactionSource = dampInteraction,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, WaterBlueAccent.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .scale(dampScale)
                    .testTag("still_damp_button_$plantId")
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = WaterBlueAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_still_damp),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaterBlueAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDryEarly()
                },
                interactionSource = dryInteraction,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .scale(dryScale)
                    .testTag("dry_early_button_$plantId")
            ) {
                Icon(
                    imageVector = Icons.Outlined.WbSunny,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_dry_early),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PetSafetyCard(
    species: BotanicalSpecies?,
    suspectedName: String,
    modifier: Modifier = Modifier
) {
    val level = species?.petSafety ?: PetSafetyLevel.UNKNOWN
    val (containerColor, accentColor, icon) = when (level) {
        PetSafetyLevel.PET_SAFE -> Triple(
            StatusThriving.copy(alpha = 0.12f),
            StatusThriving,
            Icons.Filled.CheckCircle
        )
        PetSafetyLevel.TOXIC_IRRITANT -> Triple(
            StatusWatch.copy(alpha = 0.16f),
            StatusWatch,
            Icons.Filled.Warning
        )
        PetSafetyLevel.HIGHLY_TOXIC -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            Icons.Filled.Warning
        )
        PetSafetyLevel.UNKNOWN -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Filled.Pets
        )
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = "Pet safety status",
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.pet_card_title, level.label),
                    style = MaterialTheme.typography.titleSmall,
                    color = accentColor
                )
            }
            Spacer(Modifier.height(6.dp))
            if (species != null) {
                Text(
                    text = "${species.commonName} (${species.scientificName})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.pet_compound, species.toxicCompound),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = species.clinicalSigns,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(
                    text = stringResource(R.string.pet_unmatched, suspectedName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun BotanicalSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

fun categoryDisplayColor(category: String): Color = when (category.uppercase()) {
    "HEALTHY" -> StatusThriving
    "OVERWATERING", "FUNGAL" -> WaterBlueAccent
    "UNDERWATERING", "LIGHT_STRESS" -> StatusWatch
    "PESTS", "SAFETY_BLOCK" -> StatusUrgent
    else -> StatusWatch
}

@Composable
fun VoiceEqualizerBars(
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "voice_eq")
    val h1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_1"
    )
    val h2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_3"
    )
    Row(
        modifier = modifier.height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(h1, h2, h3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height((18f * frac).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun HydrationCycleProgressBar(
    lastWateredAt: Long,
    nextCheckAt: Long,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val totalWindow = (nextCheckAt - lastWateredAt).coerceAtLeast(1L)
    val elapsed = (now - lastWateredAt).coerceAtLeast(0L)
    val rawFraction = (elapsed.toFloat() / totalWindow.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "hydration_progress"
    )
    val isOverdue = now >= nextCheckAt
    val targetBarColor = when {
        isOverdue -> MaterialTheme.colorScheme.secondary
        rawFraction >= 0.78f -> StatusWatch
        else -> MaterialTheme.colorScheme.primary
    }
    val barColor by animateColorAsState(
        targetValue = targetBarColor,
        animationSpec = tween(300),
        label = "hydration_bar_color"
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.moisture_cycle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (isOverdue) stringResource(R.string.ready_to_check)
                else stringResource(R.string.pct_elapsed, (rawFraction * 100).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = barColor
            )
        }
        LinearProgressIndicator(
            progress = { animatedFraction },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}
