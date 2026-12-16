package com.lumias.f08pro.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lumias.f08pro.R
import com.lumias.f08pro.protocol.FanMode
import com.lumias.f08pro.ui.theme.LocalLumiasPalette
import com.lumias.f08pro.ui.theme.LumiasColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean Lumias F08 Pro standing fan preview:
 * - Real stationary Lumias F08 Pro stand, remote dock, round base, and upright LUMIAS center cap.
 * - Pure snow-white / pearlescent 7-blade 3D rotor rendered cleanly at 120fps (zero dark pole
 *   artifact, zero moiré interference) inside a crisp white protective wire cage.
 * - 3D horizontal oscillation (rotationY ±28°) when horizontalSwing is active while ON.
 */
@Composable
fun AnimatedFanTurbine(
    isOn: Boolean,
    fanLevel: Int,
    mode: FanMode,
    horizontalSwing: Boolean,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val isDark = LocalLumiasPalette.current.isDark

    val targetDegPerSec = if (!isOn) {
        0f
    } else {
        val base = 150f + fanLevel.coerceIn(1, 7) * 95f
        if (mode == FanMode.SLEEP) base * 0.72f else base
    }

    var bladeAngleDeg by remember { mutableFloatStateOf(0f) }
    var currentBladeVel by remember { mutableFloatStateOf(0f) }

    val swingActive = isOn && horizontalSwing
    var swingPhaseRad by remember { mutableFloatStateOf(0f) }
    var swingAngleDeg by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(targetDegPerSec, swingActive) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)

                    val accel = if (targetDegPerSec > currentBladeVel) 3.4f else 1.8f
                    currentBladeVel += (targetDegPerSec - currentBladeVel) * (dt * accel).coerceAtMost(1f)
                    if (targetDegPerSec == 0f && abs(currentBladeVel) < 1.5f) {
                        currentBladeVel = 0f
                    }
                    if (currentBladeVel > 0f) {
                        bladeAngleDeg = (bladeAngleDeg + currentBladeVel * dt) % 360f
                    }

                    if (swingActive) {
                        swingPhaseRad = (swingPhaseRad + dt * (2f * PI.toFloat() / 4.2f)) % (2f * PI.toFloat())
                        val targetSwing = sin(swingPhaseRad) * 28f
                        swingAngleDeg += (targetSwing - swingAngleDeg) * (dt * 6f).coerceAtMost(1f)
                    } else if (abs(swingAngleDeg) > 0.15f) {
                        swingAngleDeg += (0f - swingAngleDeg) * (dt * 4.5f).coerceAtMost(1f)
                    } else {
                        swingAngleDeg = 0f
                        swingPhaseRad = 0f
                    }
                }
                lastNanos = frameNanos
            }
            if (targetDegPerSec == 0f && currentBladeVel == 0f && !swingActive && swingAngleDeg == 0f) {
                break
            }
        }
    }

    val auraColor by animateColorAsState(
        targetValue = when {
            !isOn -> Color(0xFFCBD5E1)
            mode == FanMode.SLEEP -> LumiasColors.SleepIndigo
            else -> LumiasColors.SkyCyan
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "fanAuraColor"
    )

    Box(
        modifier = modifier
            .width(230.dp)
            .height(286.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        // Soft floor shadow under the round base
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(136.dp)
                .height(22.dp)
                .offset(y = (-2).dp)
        ) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x280F172A), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.width / 2f
                ),
                topLeft = Offset.Zero,
                size = size
            )
        }

        // Layer 1: Stationary real Lumias F08 Pro pole, remote dock & round base
        Image(
            painter = painterResource(id = R.drawable.lumias_f08_stand),
            contentDescription = "Thân quạt Lumias F08 Pro",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(134.dp)
                .height(178.dp)
                .offset(y = (-4).dp)
        )

        // Ambient glow & horizontal swing indicator arcs behind head
        if (isOn) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(168.dp)
                    .offset(y = (-12).dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension / 2f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            auraColor.copy(alpha = 0.26f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )

                if (horizontalSwing) {
                    val arcR = r * 0.92f
                    val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    val leftAlpha = if (swingAngleDeg < 0f) 0.72f else 0.28f
                    val rightAlpha = if (swingAngleDeg > 0f) 0.72f else 0.28f
                    drawArc(
                        color = auraColor.copy(alpha = rightAlpha),
                        startAngle = -26f,
                        sweepAngle = 52f,
                        useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = stroke
                    )
                    drawArc(
                        color = auraColor.copy(alpha = leftAlpha),
                        startAngle = 154f,
                        sweepAngle = 52f,
                        useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = stroke
                    )
                }
            }
        }

        // Layer 2: Oscillating Fan Head (pure snow-white 7-blade rotor + crisp white cage + real LUMIAS hub)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 2.dp)
                .size(140.dp)
                .graphicsLayer {
                    rotationY = swingAngleDeg
                    translationX = sin(swingAngleDeg * PI.toFloat() / 180f) * 14f * density
                    cameraDistance = 12f * density
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTogglePower
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension / 2f

                // 1. Soft interior backing of the fan cage (adapts cleanly to Dark Mode)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF222E40), Color(0xFF1A2433), Color(0xFF121925))
                        } else {
                            listOf(Color(0xFFFDFEFF), Color(0xFFF4F8FD), Color(0xFFEBF2FA))
                        },
                        center = Offset(cx, cy),
                        radius = r * 0.94f
                    ),
                    radius = r * 0.94f,
                    center = Offset(cx, cy)
                )

                // 2. 7 crisp squared-tip trapezoidal blades matching real Lumias F08 Pro
                val bladeLen = r * 0.87f
                val bladePath = Path().apply {
                    // Straight-edged trapezoidal paddle with crisp, lightly-rounded square outer corners
                    moveTo(cx - bladeLen * 0.08f, cy - bladeLen * 0.24f)
                    // Straight leading edge fanning outward
                    lineTo(cx - bladeLen * 0.27f, cy - bladeLen * 0.90f)
                    // Crisp top-left corner (tight radius)
                    quadraticTo(
                        cx - bladeLen * 0.28f, cy - bladeLen * 0.96f,
                        cx - bladeLen * 0.21f, cy - bladeLen * 0.97f
                    )
                    // Flat-to-very-slightly-curved square outer tip
                    lineTo(cx + bladeLen * 0.14f, cy - bladeLen * 0.98f)
                    // Crisp top-right corner (tight radius)
                    quadraticTo(
                        cx + bladeLen * 0.21f, cy - bladeLen * 0.97f,
                        cx + bladeLen * 0.20f, cy - bladeLen * 0.91f
                    )
                    // Straight trailing edge back toward center hub
                    lineTo(cx + bladeLen * 0.10f, cy - bladeLen * 0.24f)
                    close()
                }

                rotate(degrees = bladeAngleDeg, pivot = Offset(cx, cy)) {
                    for (i in 0 until 7) {
                        rotate(degrees = i * (360f / 7f), pivot = Offset(cx, cy)) {
                            // Pure white-to-soft-ice shading (zero dark grey/black!)
                            drawPath(
                                path = bladePath,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFFFFFFF),
                                        Color(0xFFE7EFF8),
                                        Color(0xFFDCE7F5)
                                    ),
                                    start = Offset(cx - bladeLen * 0.15f, cy - bladeLen * 0.85f),
                                    end = Offset(cx + bladeLen * 0.35f, cy - bladeLen * 0.25f)
                                )
                            )
                            // Crisp white leading edge highlight on each blade
                            drawPath(
                                path = bladePath,
                                color = Color(0xCCFFFFFF),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }
                }

                // Subtle cool breeze shimmer ring at higher speeds
                if (isOn && currentBladeVel > 200f) {
                    val blurAlpha = ((currentBladeVel - 200f) / 650f).coerceIn(0.05f, 0.16f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                auraColor.copy(alpha = blurAlpha),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = r * 0.88f
                        ),
                        radius = r * 0.88f,
                        center = Offset(cx, cy)
                    )
                }

                // 3. Stationary crisp white protective wire grille
                val wireColor = Color(0xAAFFFFFF)
                val subtleWireShadow = Color(0x2494A3B8)
                val spokeCount = 42
                for (i in 0 until spokeCount) {
                    val rad = (i * (360f / spokeCount)) * (PI.toFloat() / 180f)
                    val innerR = r * 0.24f
                    val outerR = r * 0.94f
                    val sx = cx + cos(rad) * innerR
                    val sy = cy + sin(rad) * innerR
                    val ex = cx + cos(rad) * outerR
                    val ey = cy + sin(rad) * outerR
                    drawLine(
                        color = subtleWireShadow,
                        start = Offset(sx, sy),
                        end = Offset(ex, ey),
                        strokeWidth = 1.1.dp.toPx()
                    )
                    drawLine(
                        color = wireColor,
                        start = Offset(sx, sy),
                        end = Offset(ex, ey),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }

                // 2 concentric reinforcement rings like the real Lumias F08 Pro cage
                drawCircle(
                    color = Color(0x3394A3B8),
                    radius = r * 0.62f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = Color(0xBBFFFFFF),
                    radius = r * 0.62f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.7.dp.toPx())
                )

                // Outer white plastic bezel ring
                drawCircle(
                    color = Color(0x3094A3B8),
                    radius = r * 0.95f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = Color(0xF5FFFFFF),
                    radius = r * 0.945f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }

            // 4. Stationary real LUMIAS center hub cap
            Image(
                painter = painterResource(id = R.drawable.lumias_f08_hub),
                contentDescription = "Logo Lumias",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
