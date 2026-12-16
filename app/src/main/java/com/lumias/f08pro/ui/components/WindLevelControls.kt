package com.lumias.f08pro.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumias.f08pro.data.WindControlStyle
import com.lumias.f08pro.protocol.LumiasProtocol
import com.lumias.f08pro.ui.theme.LocalLumiasPalette
import com.lumias.f08pro.ui.theme.LumiasColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WindLevelControlHost(
    style: WindControlStyle,
    currentLevel: Int,
    isPowerOn: Boolean,
    onSelectLevel: (Int) -> Unit
) {
    when (style) {
        WindControlStyle.SWIPE -> SwipeWindBar(currentLevel, isPowerOn, onSelectLevel)
        WindControlStyle.VERTICAL -> VerticalSingleNumberWindControl(currentLevel, isPowerOn, onSelectLevel)
        WindControlStyle.SLIDER -> SliderWindBar(currentLevel, isPowerOn, onSelectLevel)
        WindControlStyle.DIAL -> CircularDialWindControl(currentLevel, isPowerOn, onSelectLevel)
    }
}

@Composable
private fun SwipeWindBar(
    currentLevel: Int,
    isPowerOn: Boolean,
    onSelectLevel: (Int) -> Unit
) {
    val p = LocalLumiasPalette.current
    val view = LocalView.current
    val count = LumiasProtocol.MAX_LEVEL - LumiasProtocol.MIN_LEVEL + 1
    var isDragging by remember { mutableStateOf(false) }
    var dragLevelFloat by remember(currentLevel) {
        mutableFloatStateOf(currentLevel.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL).toFloat())
    }

    val barScale by animateFloatAsState(
        targetValue = if (isDragging) 1.025f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "windBarScale"
    )

    val displayLevel = if (isDragging) {
        dragLevelFloat.roundToInt().coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
    } else {
        currentLevel.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = barScale
                scaleY = barScale
            },
        shape = RoundedCornerShape(50),
        color = p.subtleSurface,
        border = BorderStroke(1.dp, p.cardBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val slotPx = with(LocalDensity.current) { (maxWidth / count).toPx() }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(count, currentLevel) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                val idx = (offset.x / slotPx).toInt().coerceIn(0, count - 1)
                                dragLevelFloat = (LumiasProtocol.MIN_LEVEL + idx).toFloat()
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val prev = dragLevelFloat.roundToInt()
                                dragLevelFloat = (dragLevelFloat + dragAmount / slotPx)
                                    .coerceIn(LumiasProtocol.MIN_LEVEL.toFloat(), LumiasProtocol.MAX_LEVEL.toFloat())
                                if (dragLevelFloat.roundToInt() != prev) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            },
                            onDragEnd = {
                                val snapped = dragLevelFloat.roundToInt()
                                    .coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
                                isDragging = false
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectLevel(snapped)
                            },
                            onDragCancel = { isDragging = false }
                        )
                    },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (lvl in LumiasProtocol.MIN_LEVEL..LumiasProtocol.MAX_LEVEL) {
                    val active = (isPowerOn || isDragging) && displayLevel == lvl
                    val filled = (isPowerOn || isDragging) && lvl < displayLevel
                    val chipBg by animateColorAsState(
                        targetValue = when {
                            active -> LumiasColors.AppleBlue
                            filled -> LumiasColors.AppleBlue.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "swipeBg_$lvl"
                    )
                    val txtColor by animateColorAsState(
                        targetValue = when {
                            active -> Color.White
                            filled -> LumiasColors.AppleBlue
                            else -> p.muted
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "swipeTxt_$lvl"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(chipBg)
                            .border(1.dp, if (active) Color(0x99FFFFFF) else Color.Transparent, RoundedCornerShape(50))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectLevel(lvl)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$lvl",
                            color = txtColor,
                            fontSize = if (active) 16.sp else 14.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalSingleNumberWindControl(
    currentLevel: Int,
    isPowerOn: Boolean,
    onSelectLevel: (Int) -> Unit
) {
    val p = LocalLumiasPalette.current
    val view = LocalView.current
    var activeLevel by remember(currentLevel) {
        mutableIntStateOf(currentLevel.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL))
    }
    var isDragging by remember { mutableStateOf(false) }
    var dragAccumPx by remember { mutableFloatStateOf(0f) }
    val stepThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }

    val cardScale by animateFloatAsState(
        targetValue = if (isDragging) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "vertWindScale"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.56f)
                .height(116.dp)
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .pointerInput(currentLevel) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragAccumPx = 0f
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            // Swipe UP (negative dragAmount) -> increase level; Swipe DOWN -> decrease
                            dragAccumPx -= dragAmount
                            while (dragAccumPx >= stepThresholdPx) {
                                dragAccumPx -= stepThresholdPx
                                if (activeLevel < LumiasProtocol.MAX_LEVEL) {
                                    activeLevel++
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                            while (dragAccumPx <= -stepThresholdPx) {
                                dragAccumPx += stepThresholdPx
                                if (activeLevel > LumiasProtocol.MIN_LEVEL) {
                                    activeLevel--
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            dragAccumPx = 0f
                            onSelectLevel(activeLevel)
                        },
                        onDragCancel = {
                            isDragging = false
                            dragAccumPx = 0f
                            activeLevel = currentLevel.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
                        }
                    )
                },
            shape = RoundedCornerShape(24.dp),
            color = if (isPowerOn || isDragging) p.softBlueSurface else p.subtleSurface,
            border = BorderStroke(
                width = if (isDragging) 1.5.dp else 1.dp,
                color = if (isDragging) LumiasColors.AppleBlue.copy(alpha = 0.6f) else p.cardBorder
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Vuốt lên tăng",
                    tint = if (activeLevel < LumiasProtocol.MAX_LEVEL) LumiasColors.AppleBlue else LumiasColors.MutedSteel.copy(alpha = 0.3f),
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (activeLevel < LumiasProtocol.MAX_LEVEL) {
                                activeLevel++
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectLevel(activeLevel)
                            }
                        }
                )

                AnimatedContent(
                    targetState = activeLevel,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                        } else {
                            (slideInVertically { -it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
                        }
                    },
                    label = "vertLevelNum"
                ) { lvl ->
                    Text(
                        text = "$lvl",
                        color = if (isPowerOn || isDragging) LumiasColors.AppleBlue else p.ink,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 46.sp
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Vuốt xuống giảm",
                    tint = if (activeLevel > LumiasProtocol.MIN_LEVEL) LumiasColors.AppleBlue else LumiasColors.MutedSteel.copy(alpha = 0.3f),
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (activeLevel > LumiasProtocol.MIN_LEVEL) {
                                activeLevel--
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectLevel(activeLevel)
                            }
                        }
                )
            }
        }
        Text(
            text = "Vuốt lên để tăng · Vuốt xuống để giảm",
            color = p.muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SliderWindBar(
    currentLevel: Int,
    isPowerOn: Boolean,
    onSelectLevel: (Int) -> Unit
) {
    val p = LocalLumiasPalette.current
    val view = LocalView.current
    var sliderVal by remember(currentLevel) {
        mutableFloatStateOf(currentLevel.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL).toFloat())
    }
    var lastHapticLvl by remember(currentLevel) { mutableIntStateOf(currentLevel) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Slider(
            value = sliderVal,
            onValueChange = { next ->
                sliderVal = next
                val rounded = next.roundToInt().coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
                if (rounded != lastHapticLvl) {
                    lastHapticLvl = rounded
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            },
            onValueChangeFinished = {
                val snapped = sliderVal.roundToInt().coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
                onSelectLevel(snapped)
            },
            valueRange = LumiasProtocol.MIN_LEVEL.toFloat()..LumiasProtocol.MAX_LEVEL.toFloat(),
            steps = LumiasProtocol.MAX_LEVEL - LumiasProtocol.MIN_LEVEL - 1,
            colors = SliderDefaults.colors(
                thumbColor = LumiasColors.AppleBlue,
                activeTrackColor = if (isPowerOn) LumiasColors.AppleBlue else LumiasColors.AppleBlue.copy(alpha = 0.55f),
                inactiveTrackColor = p.inactiveTrack,
                activeTickColor = Color.White,
                inactiveTickColor = p.muted.copy(alpha = 0.45f)
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            for (lvl in LumiasProtocol.MIN_LEVEL..LumiasProtocol.MAX_LEVEL) {
                val active = sliderVal.roundToInt() == lvl
                Text(
                    text = "$lvl",
                    color = if (active) LumiasColors.AppleBlue else LumiasColors.MutedSteel,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun CircularDialWindControl(
    currentLevel: Int,
    isPowerOn: Boolean,
    onSelectLevel: (Int) -> Unit
) {
    val p = LocalLumiasPalette.current
    val view = LocalView.current
    var activeLevel by remember(currentLevel) {
        mutableIntStateOf(currentLevel.coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL))
    }
    var isDragging by remember { mutableStateOf(false) }

    fun levelFromOffset(offset: Offset, size: Size): Int {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val angleRad = atan2(offset.y - cy, offset.x - cx)
        var deg = (angleRad * 180.0 / PI).toFloat()
        if (deg < 0f) deg += 360f
        // Arc spans 150° (bottom-left) clockwise 240° to 390° (30° bottom-right)
        val rel = if (deg < 90f) deg + 360f - 150f else deg - 150f
        val clamped = rel.coerceIn(0f, 240f)
        val fraction = clamped / 240f
        return (LumiasProtocol.MIN_LEVEL + (fraction * (LumiasProtocol.MAX_LEVEL - LumiasProtocol.MIN_LEVEL)).roundToInt())
            .coerceIn(LumiasProtocol.MIN_LEVEL, LumiasProtocol.MAX_LEVEL)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(164.dp)
                .pointerInput(currentLevel) {
                    detectTapGestures { offset ->
                        val lvl = levelFromOffset(offset, Size(size.width.toFloat(), size.height.toFloat()))
                        activeLevel = lvl
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectLevel(lvl)
                    }
                }
                .pointerInput(currentLevel) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val lvl = levelFromOffset(offset, Size(size.width.toFloat(), size.height.toFloat()))
                            if (lvl != activeLevel) {
                                activeLevel = lvl
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val lvl = levelFromOffset(change.position, Size(size.width.toFloat(), size.height.toFloat()))
                            if (lvl != activeLevel) {
                                activeLevel = lvl
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        },
                        onDragEnd = {
                            isDragging = false
                            onSelectLevel(activeLevel)
                        },
                        onDragCancel = { isDragging = false }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 14.dp.toPx()
                val pad = strokeW / 2f + 6.dp.toPx()
                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                val topLeft = Offset(pad, pad)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = arcSize.width / 2f

                // Track background arc (240 deg)
                drawArc(
                    color = p.inactiveTrack,
                    startAngle = 150f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Active sweep arc
                val frac = (activeLevel - LumiasProtocol.MIN_LEVEL).toFloat() /
                    (LumiasProtocol.MAX_LEVEL - LumiasProtocol.MIN_LEVEL).toFloat()
                val sweep = (frac * 240f).coerceAtLeast(8f)
                if (isPowerOn || isDragging) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(LumiasColors.SkyCyan, LumiasColors.AppleBlue, LumiasColors.DeepSapphire)
                        ),
                        startAngle = 150f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                // 7 level dots around arc
                for (i in 0 until 7) {
                    val deg = 150f + i * (240f / 6f)
                    val rad = deg * (PI.toFloat() / 180f)
                    val dx = cx + cos(rad) * radius
                    val dy = cy + sin(rad) * radius
                    val isCurrent = (i + 1) == activeLevel
                    drawCircle(
                        color = if (isCurrent) Color.White else Color(0x99FFFFFF),
                        radius = if (isCurrent) 5.dp.toPx() else 2.2.dp.toPx(),
                        center = Offset(dx, dy)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$activeLevel",
                    color = if (isPowerOn || isDragging) LumiasColors.AppleBlue else p.muted,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 36.sp
                )
                Text(
                    text = "Xoay chỉnh cấp",
                    color = p.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
