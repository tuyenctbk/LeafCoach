package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.OnForestPrimary
import com.example.ui.theme.SplashEmeraldBase
import com.example.ui.theme.SplashEmeraldDeep
import com.example.ui.theme.SplashGoldAccent
import com.example.ui.theme.SplashMintGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LeafCoachSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emblemScale = remember { Animatable(0.80f) }
    val emblemAlpha = remember { Animatable(0f) }
    val emblemRotation = remember { Animatable(-8f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(24f) }
    val pillAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.68f) }
    val progressBar = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        launch {
            emblemAlpha.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
        launch {
            emblemScale.animateTo(
                1f,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            emblemRotation.animateTo(
                0f,
                spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            ringScale.animateTo(1.18f, tween(980, easing = FastOutSlowInEasing))
        }
        launch {
            progressBar.animateTo(1f, tween(1180, easing = FastOutSlowInEasing))
        }
        delay(170)
        launch {
            textAlpha.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 240f))
        }
        delay(160)
        launch {
            pillAlpha.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
        delay(920)
        onFinished()
    }

    val pulseTransition = rememberInfiniteTransition(label = "splash_aura")
    val haloAlpha by pulseTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_alpha"
    )
    val orbitAngle by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )
    val ringBreath by pulseTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_breath"
    )

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(340, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 1.06f, animationSpec = tween(340, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            SplashEmeraldBase,
                            SplashEmeraldBase,
                            SplashEmeraldDeep
                        )
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                )
                .testTag("leafcoach_splash_overlay")
        ) {
            // Botanical aura rings, dewdrop golden bloom & orbiting light motes
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.5f, size.height * 0.43f)
                val baseRadius = size.minDimension * 0.23f * ringScale.value * ringBreath

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SplashGoldAccent.copy(alpha = haloAlpha * 0.65f),
                            SplashMintGlow.copy(alpha = haloAlpha * 0.55f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseRadius * 2.1f
                    ),
                    radius = baseRadius * 2.1f,
                    center = center
                )
                drawCircle(
                    color = SplashMintGlow.copy(alpha = 0.20f),
                    radius = baseRadius * 1.12f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = SplashGoldAccent.copy(alpha = 0.16f),
                    radius = baseRadius * 1.52f,
                    center = center,
                    style = Stroke(width = 1.1.dp.toPx())
                )

                val ringR = baseRadius * 1.52f
                for (i in 0 until 4) {
                    val deg = orbitAngle + i * 90f
                    val rad = deg * (PI / 180.0)
                    val dotCenter = Offset(
                        x = center.x + (cos(rad) * ringR).toFloat(),
                        y = center.y + (sin(rad) * ringR).toFloat()
                    )
                    drawCircle(
                        color = if (i % 2 == 0) SplashMintGlow.copy(alpha = 0.65f)
                        else SplashGoldAccent.copy(alpha = 0.72f),
                        radius = if (i % 2 == 0) 3.4.dp.toPx() else 2.6.dp.toPx(),
                        center = dotCenter
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(32.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SplashEmeraldBase,
                    border = BorderStroke(1.5.dp, SplashGoldAccent.copy(alpha = 0.52f)),
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .size(144.dp)
                        .graphicsLayer {
                            scaleX = emblemScale.value
                            scaleY = emblemScale.value
                            alpha = emblemAlpha.value
                            rotationZ = emblemRotation.value
                        }
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_leafcoach_emblem_1796290687905),
                        contentDescription = "LeafCoach botanical emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }

                Spacer(Modifier.height(26.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        alpha = textAlpha.value
                        translationY = textOffsetY.value
                    }
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayLarge,
                        color = OnForestPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.splash_subtitle),
                        style = MaterialTheme.typography.titleMedium,
                        color = SplashMintGlow
                    )
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, SplashMintGlow.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.alpha(pillAlpha.value)
                    ) {
                        Text(
                            text = stringResource(R.string.splash_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = SplashGoldAccent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(28.dp))
                    Canvas(
                        modifier = Modifier
                            .width(132.dp)
                            .height(4.dp)
                    ) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.14f),
                            size = size,
                            cornerRadius = CornerRadius(size.height / 2f)
                        )
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(SplashMintGlow, SplashGoldAccent)
                            ),
                            size = Size(size.width * progressBar.value, size.height),
                            cornerRadius = CornerRadius(size.height / 2f)
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.splash_tap_hint),
                style = MaterialTheme.typography.labelSmall,
                color = OnForestPrimary.copy(alpha = 0.45f * pillAlpha.value),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp)
            )
        }
    }
}
