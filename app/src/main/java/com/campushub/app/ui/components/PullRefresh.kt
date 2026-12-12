package com.campushub.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.campushub.app.ui.theme.CampusSurfaces.cardDepth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campushub.app.ui.theme.CampusTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 下拉刷新的四个阶段。 */
private enum class PullPhase { IDLE, PULLING, READY, REFRESHING, COMPLETE }

/**
 * 灵动手势下拉刷新：
 * - 下拉带橡皮筋阻尼；
 * - 达到阈值触发震动，文案变为「松开刷新」；
 * - 松手后圆圈持续飞速打转，文案「正在刷新…」；
 * - 完成后短暂显示「刷新完成」，再弹簧回弹收起。
 */
@Composable
fun CampusPullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = CampusTheme.palette
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val thresholdPx = with(density) { 64.dp.toPx() }
    val maxDragPx = with(density) { 160.dp.toPx() }
    val headerPx = with(density) { 64.dp.toPx() }
    val minTopPx = with(density) { 4.dp.roundToPx() }

    val pullOffset = remember { Animatable(0f) }
    var readyHaptic by remember { mutableStateOf(false) }
    val completedState = remember { mutableStateOf(false) }
    val refreshingState = rememberUpdatedState(isRefreshing)
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val interactionLocked by rememberUpdatedState(isRefreshing || completedState.value)


    // 只在刷新态创建无限动画；完成态停止打转切为弹簧勾选图标，IDLE 下不逐帧重组。
    val spinAngleState = rememberPullSpinAngle(active = isRefreshing)

    // 外部刷新状态驱动：进入时停在阈值位并打转，结束时显示「刷新完成」再回弹
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            completedState.value = false
            pullOffset.animateTo(thresholdPx, spring(stiffness = 600f))
        } else {
            if (pullOffset.value > 1f) {
                completedState.value = true
                delay(520L)
            }
            pullOffset.animateTo(0f, spring(stiffness = 600f))
            completedState.value = false
            readyHaptic = false
        }
    }

    val phase by remember(thresholdPx) {
        derivedStateOf {
            when {
                refreshingState.value -> PullPhase.REFRESHING
                completedState.value -> PullPhase.COMPLETE
                pullOffset.value >= thresholdPx -> PullPhase.READY
                pullOffset.value > 1f -> PullPhase.PULLING
                else -> PullPhase.IDLE
            }
        }
    }

    val hintText = when (phase) {
        PullPhase.IDLE -> ""
        PullPhase.PULLING -> "下拉刷新"
        PullPhase.READY -> "松开刷新"
        PullPhase.REFRESHING -> "正在刷新…"
        PullPhase.COMPLETE -> "刷新完成"
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0 && pullOffset.value > 0f) {
                    if (!interactionLocked) {
                        val next = (pullOffset.value + available.y).coerceAtLeast(0f)
                        scope.launch { pullOffset.snapTo(next) }
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0f && !interactionLocked) {
                    val next = (pullOffset.value + available.y * 0.45f).coerceAtMost(maxDragPx)
                    scope.launch { pullOffset.snapTo(next) }
                    if (next >= thresholdPx && !readyHaptic) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        readyHaptic = true
                    } else if (next < thresholdPx && readyHaptic) {
                        readyHaptic = false
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!interactionLocked) {
                    if (pullOffset.value >= thresholdPx) {
                        currentOnRefresh()
                    } else {
                        pullOffset.animateTo(0f, spring(stiffness = 700f))
                        readyHaptic = false
                    }
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    ) {
        // 内容层跟随手指下移
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, pullOffset.value.roundToInt()) },
            content = content
        )

        // 顶部悬浮指示器：圆环 / 勾选图标 + 状态文案（位移与旋转全部延迟到 Layout/Draw 阶段）
        if (phase != PullPhase.IDLE) {
            val isComplete = phase == PullPhase.COMPLETE
            val checkPopScale by animateFloatAsState(
                targetValue = if (isComplete) 1f else 0.55f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "pullCheckPop"
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .offset {
                        IntOffset(
                            x = 0,
                            y = (pullOffset.value - headerPx).roundToInt().coerceAtLeast(minTopPx)
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .cardDepth(CircleShape)
                        .background(palette.surface, CircleShape)
                        .border(1.dp, palette.line, CircleShape)
                        .padding(7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isComplete) {
                        Canvas(
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = checkPopScale
                                    scaleY = checkPopScale
                                }
                        ) {
                            val strokeW = 2.4.dp.toPx()
                            val path = Path().apply {
                                moveTo(size.width * 0.22f, size.height * 0.52f)
                                lineTo(size.width * 0.43f, size.height * 0.72f)
                                lineTo(size.width * 0.79f, size.height * 0.30f)
                            }
                            drawPath(
                                path = path,
                                color = palette.water,
                                style = Stroke(
                                    width = strokeW,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    } else {
                        CircularProgressIndicator(
                            progress = {
                                if (isRefreshing) 0.72f
                                else (pullOffset.value / thresholdPx).coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    rotationZ = if (isRefreshing) {
                                        spinAngleState.value
                                    } else {
                                        (pullOffset.value / thresholdPx).coerceIn(0f, 1f) * 280f
                                    }
                                },
                            color = palette.water,
                            strokeWidth = 2.5.dp,
                            trackColor = palette.waterSoft
                        )
                    }
                }
                if (hintText.isNotEmpty()) {
                    Text(
                        text = hintText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink2
                    )
                }
            }
        }
    }
}

/** 仅在刷新/完成态创建旋转动画，返回 State 供 Draw 阶段读取；其他状态返回常量 0f。 */
@Composable
private fun rememberPullSpinAngle(active: Boolean): State<Float> {
    if (!active) return remember { mutableFloatStateOf(0f) }
    val spin = rememberInfiniteTransition(label = "pullSpin")
    return spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinAngle"
    )
}
