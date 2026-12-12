package com.campushub.app.ui.home.bento

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.clipToBounds
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.campushub.app.core.plugin.BentoCardSize
import com.campushub.app.core.plugin.CardSpec
import com.campushub.app.core.plugin.GlanceModel
import com.campushub.app.core.plugin.GlanceTarget
import com.campushub.app.core.settings.CardLayoutCodec
import com.campushub.app.core.settings.CardLayoutEntry
import com.campushub.app.ui.components.CampusButton
import com.campushub.app.ui.components.ButtonSize
import com.campushub.app.ui.components.LocalLargeFont
import com.campushub.app.ui.home.GlanceCard
import com.campushub.app.ui.theme.CampusTheme
import com.campushub.app.ui.theme.CampusTokens
import com.campushub.app.ui.theme.CampusSurfaces.cardDepth

/** 拖拽缩放时的实时预览尺寸与位移（像素）。 */
private data class BentoResizePreview(
    val cardId: String,
    val width: Int,
    val height: Int,
    val offsetX: Int = 0,
    val offsetY: Int = 0
)

private val ResizeHandle.alignment: Alignment
    get() = when (this) {
        ResizeHandle.TOP -> Alignment.TopCenter
        ResizeHandle.BOTTOM -> Alignment.BottomCenter
        ResizeHandle.START -> Alignment.CenterStart
        ResizeHandle.END -> Alignment.CenterEnd
    }

private val ResizeHandle.description: String
    get() = when (this) {
        ResizeHandle.TOP -> "向上拉伸或收缩"
        ResizeHandle.BOTTOM -> "向下拉伸或收缩"
        ResizeHandle.START -> "向左拉伸或收缩"
        ResizeHandle.END -> "向右拉伸或收缩"
    }

/**
 * 绝对定位的便当盒布局。
 *
 * 正常字号：行高固定 `CampusTokens.Card.unitHeight`，卡片按跨度取固定尺寸。
 * 大字号：先用 `maxIntrinsicHeight` 量出每张卡的真实内容高度，把单行卡所在的
 * 行抬到内容高度；跨两行的卡若两行之和仍不够，就把差额加到第二行。
 * 这样文字只会让卡片长高，不会被裁掉（见 `docs/bento-contract.md`）。
 */
@Composable
private fun BentoGrid(
    cells: List<BentoCell>,
    rowCount: Int,
    onUnitWidthMeasured: (Int) -> Unit,
    modifier: Modifier = Modifier,
    largeFont: Boolean = false,
    preview: BentoResizePreview? = null,
    content: @Composable (Int, BentoCell) -> Unit
) {
    Layout(content = { cells.forEachIndexed { index, cell -> content(index, cell) } }, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = CampusTokens.Space.gridGap.roundToPx()
        val unitH = CampusTokens.Card.unitHeight.roundToPx()
        val width = constraints.maxWidth
        val unitW = (width - gap) / 2
        onUnitWidthMeasured(unitW)

        val rowHeights = IntArray(rowCount.coerceAtLeast(0)) { unitH }

        if (largeFont) {
            // 1) 单行卡先抬行高
            cells.forEachIndexed { index, cell ->
                if (cell.rowSpan != 1) return@forEachIndexed
                val spanW = unitW * cell.colSpan + gap * (cell.colSpan - 1)
                val contentH = runCatching { measurables[index].maxIntrinsicHeight(spanW) }
                    .getOrDefault(unitH)
                if (cell.row in rowHeights.indices) {
                    rowHeights[cell.row] = maxOf(rowHeights[cell.row], contentH)
                }
            }
            // 2) 跨两行的卡，把差额补到第二行
            cells.forEachIndexed { index, cell ->
                if (cell.rowSpan != 2) return@forEachIndexed
                val spanW = unitW * cell.colSpan + gap * (cell.colSpan - 1)
                val contentH = runCatching { measurables[index].maxIntrinsicHeight(spanW) }
                    .getOrDefault(unitH * 2 + gap)
                val first = cell.row
                val second = cell.row + 1
                if (first in rowHeights.indices && second in rowHeights.indices) {
                    val available = rowHeights[first] + rowHeights[second] + gap
                    if (available < contentH) rowHeights[second] += contentH - available
                }
            }
        }

        val rowOffsets = IntArray(rowHeights.size)
        var acc = 0
        for (i in rowHeights.indices) {
            rowOffsets[i] = acc
            acc += rowHeights[i] + gap
        }

        val placeables = measurables.mapIndexed { index, measurable ->
            val cell = cells[index]
            val spanW = unitW * cell.colSpan + gap * (cell.colSpan - 1)
            val spanH = (0 until cell.rowSpan).sumOf { r ->
                rowHeights.getOrElse(cell.row + r) { unitH }
            } + gap * (cell.rowSpan - 1)
            val w = if (preview != null && preview.cardId == cell.entry.id) preview.width else spanW
            val h = if (preview != null && preview.cardId == cell.entry.id) preview.height else spanH
            measurable.measure(Constraints.fixed(w, h))
        }

        val totalH = if (rowHeights.isEmpty()) 0 else acc - gap
        layout(width, totalH) {
            placeables.forEachIndexed { index, placeable ->
                val cell = cells[index]
                val ox = if (preview != null && preview.cardId == cell.entry.id) preview.offsetX else 0
                val oy = if (preview != null && preview.cardId == cell.entry.id) preview.offsetY else 0
                placeable.placeRelative(
                    x = cell.col * (unitW + gap) + ox,
                    y = rowOffsets.getOrElse(cell.row) { 0 } + oy
                )
            }
        }
    }
}

/**
 * 便当盒交互网格。
 *
 * 1. 非编辑态只响应「点击」与「长按进入编辑」，纵向滑动完全交给父级 LazyColumn；
 * 2. 编辑态按住卡片拖动换位、四颗圆点实时拉伸；
 * 3. 编辑态每张卡右上角「×」把它从首页移除（进插件页「可添加」）。
 */
@Composable
fun InteractiveBentoSection(
    cards: List<CardLayoutEntry>,
    glanceFor: (String) -> GlanceModel,
    specFor: (String) -> CardSpec,
    onTarget: (cardId: String, target: GlanceTarget) -> Unit,
    isEditMode: Boolean,
    onEnterEditMode: () -> Unit,
    onSetCardSize: (String, BentoCardSize) -> Unit,
    onSwapCards: (String, String) -> Unit,
    onHideCard: (String) -> Unit,
    onCardBounds: (Map<String, Rect>) -> Unit,
    onExitEditMode: () -> Unit,
    modifier: Modifier = Modifier,
    onUpdateLayout: ((List<CardLayoutEntry>) -> Unit)? = null,
    onInteractingChanged: ((Boolean) -> Unit)? = null,
    onFirstCardBounds: ((Rect?) -> Unit)? = null
) {
    val palette = CampusTheme.palette
    val largeFont = LocalLargeFont.current
    val haptic = LocalHapticFeedback.current
    val cardBounds = remember { HashMap<String, Rect>() }
    val animScope = rememberCoroutineScope()
    var draggingCardId by remember { mutableStateOf<String?>(null) }
    val dragOffsetState = remember { mutableStateOf(Offset.Zero) }
    var dropTargetId by remember { mutableStateOf<String?>(null) }

    var resizingId by remember { mutableStateOf<String?>(null) }
    var activeHandle by remember { mutableStateOf<ResizeHandle?>(null) }
    var resizeBaseW by remember { mutableFloatStateOf(0f) }
    var resizeBaseH by remember { mutableFloatStateOf(0f) }
    var resizeWFloat by remember { mutableFloatStateOf(0f) }
    var resizeHFloat by remember { mutableFloatStateOf(0f) }
    val resizeW = resizeWFloat.toInt()
    val resizeH = resizeHFloat.toInt()
    var localLayoutOverride by remember { mutableStateOf<List<CardLayoutEntry>?>(null) }
    LaunchedEffect(cards) {
        if (localLayoutOverride == cards) {
            localLayoutOverride = null
        }
    }
    val currentCards = localLayoutOverride ?: cards
    val cells = remember(currentCards, specFor) { layoutBentoGrid(currentCards, specFor) }
    val rowCount = remember(cells) { cells.maxOfOrNull { it.row + it.rowSpan } ?: 0 }
    val isInteracting = draggingCardId != null || resizingId != null
    if (onInteractingChanged != null) {
        LaunchedEffect(isInteracting) {
            onInteractingChanged(isInteracting)
        }
    }

    val density = LocalDensity.current
    val gapPx = with(density) { CampusTokens.Space.gridGap.roundToPx() }
    val unitHpx = with(density) { CampusTokens.Card.unitHeight.roundToPx() }
    val hitSlopPx = with(density) { 10.dp.toPx() }
    val tallH = unitHpx * 2 + gapPx
    // 非 Snapshot 状态记录最新测得的单格宽度，供拖拽缩放与 Draw 阶段位移动画按需读取，无需 BoxWithConstraints 子组合。
    val measuredUnitWRef = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    fun currentUnitWpx(): Int = measuredUnitWRef.get().coerceAtLeast(1)
    fun currentWideW(): Int = currentUnitWpx() * 2 + gapPx

    Column(modifier = modifier.fillMaxWidth()) {
        if (rowCount > 0) {
            val preview = resizingId?.let { id ->
                val ox = when {
                    activeHandle == ResizeHandle.START && resizeW > resizeBaseW.toInt() -> -(resizeW - resizeBaseW.toInt())
                    else -> 0
                }
                val oy = when {
                    activeHandle == ResizeHandle.TOP && resizeH > resizeBaseH.toInt() -> -(resizeH - resizeBaseH.toInt())
                    else -> 0
                }
                BentoResizePreview(id, resizeW, resizeH, offsetX = ox, offsetY = oy)
            }

            val firstCardId = currentCards.firstOrNull()?.id
            BentoGrid(
                cells = cells,
                rowCount = rowCount,
                onUnitWidthMeasured = { measuredUnitWRef.set(it) },
                largeFont = largeFont,
                preview = preview
            ) { index, cell ->
                val cardId = cell.entry.id
                val spec = specFor(cardId)
                val isDragging = draggingCardId == cardId
                val isResizing = resizingId == cardId
                val isFirstCard = cardId == firstCardId
                val minColSpan = if (isFirstCard && spec.supportsFullWidth) 2 else 1

                val effectiveSize = if (isResizing) {
                    val unitWpx = currentUnitWpx()
                    val wideW = currentWideW()
                    val candidateCol = if (resizeWFloat > (unitWpx + wideW) / 2f) 2 else 1
                    val candidateRow = if (resizeHFloat > (unitHpx + tallH) / 2f) 2 else 1
                    val clampedCol = maxOf(minColSpan, candidateCol)
                    val candidate = BentoCardSize.of(clampedCol, candidateRow)
                    if (candidate in spec.supportedSizes) candidate else cell.entry.size
                } else {
                    cell.entry.size
                }

                InteractiveBentoCard(
                    entry = cell.entry,
                    // 入场错峰：每张卡按网格顺序延后 40ms，最多 320ms
                    entranceIndex = index,
                    glance = glanceFor(cardId),
                    spec = spec,
                    col = cell.col,
                    row = cell.row,
                    unitWProvider = ::currentUnitWpx,
                    gapPx = gapPx,
                    unitHpx = unitHpx,
                    isFirstCard = isFirstCard,
                    trackBounds = isEditMode || (isFirstCard && onFirstCardBounds != null),
                    effectiveSize = effectiveSize,
                    modifier = Modifier.fillMaxSize(),
                    isEditMode = isEditMode,
                    isDragging = isDragging,
                    isResizing = isResizing,
                    isDropTarget = dropTargetId == cardId && draggingCardId != cardId,
                    dragOffsetProvider = { if (isDragging) dragOffsetState.value else Offset.Zero },
                    onBoundsChanged = { rect ->
                        cardBounds[cardId] = rect
                        if (onFirstCardBounds != null && isFirstCard) {
                            onFirstCardBounds(rect)
                        }
                    },
                    onTap = { glanceFor(cardId).tapTarget?.let { onTarget(cardId, it) } },
                    onExitEditMode = onExitEditMode,
                    onLongPressWake = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onEnterEditMode()
                    },
                    onDragStart = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!isEditMode) onEnterEditMode()
                        draggingCardId = cardId
                        dragOffsetState.value = Offset.Zero
                        dropTargetId = null
                    },
                    onDragDelta = { delta ->
                        val nextOffset = dragOffsetState.value + delta
                        dragOffsetState.value = nextOffset
                        val currentRect = cardBounds[cardId]
                        if (currentRect != null) {
                            val probePoint = currentRect.center + nextOffset
                            val hit = cardBounds.entries.firstOrNull { (otherId, rect) ->
                                otherId != cardId &&
                                    rect.inflate(hitSlopPx).contains(probePoint) &&
                                    canSwapCards(currentCards, cardId, otherId) { id ->
                                        specFor(id).supportsFullWidth
                                    }
                            }?.key
                            if (hit != dropTargetId) {
                                dropTargetId = hit
                                if (hit != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        val target = dropTargetId
                        draggingCardId = null
                        dragOffsetState.value = Offset.Zero
                        dropTargetId = null
                        if (target != null &&
                            canSwapCards(currentCards, cardId, target) { id ->
                                specFor(id).supportsFullWidth
                            }
                        ) {
                            onSwapCards(cardId, target)
                        }
                    },
                    onResizeStart = { handle ->
                        val unitWpx = currentUnitWpx()
                        val wideW = currentWideW()
                        activeHandle = handle
                        val baseW = if (cell.colSpan == 1) unitWpx.toFloat() else wideW.toFloat()
                        val baseH = if (cell.rowSpan == 1) unitHpx.toFloat() else tallH.toFloat()
                        resizeBaseW = baseW
                        resizeBaseH = baseH
                        resizeWFloat = baseW
                        resizeHFloat = baseH
                        resizingId = cardId
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onResizeDelta = { deltaSigned ->
                        val unitWpx = currentUnitWpx()
                        val wideW = currentWideW()
                        val axis = computeAxisResizeOptions(cell.entry.size, spec, isFirstCard)
                        val validCols = buildSet {
                            add(cell.entry.size.colSpan)
                            axis.horizontalTarget?.let { add(it.colSpan) }
                        }
                        val validRows = buildSet {
                            add(cell.entry.size.rowSpan)
                            axis.verticalTarget?.let { add(it.rowSpan) }
                        }
                        val minW = (if (1 in validCols) unitWpx else wideW).toFloat()
                        val maxW = (if (2 in validCols) wideW else unitWpx).toFloat()
                        val minH = (if (1 in validRows) unitHpx else tallH).toFloat()
                        val maxH = (if (2 in validRows) tallH else unitHpx).toFloat()

                        if (activeHandle?.isHorizontal == true) {
                            val next = resizeWFloat + deltaSigned
                            resizeWFloat = when {
                                next < minW -> minW - (minW - next) * 0.35f
                                next > maxW -> maxW + (next - maxW) * 0.35f
                                else -> next
                            }
                        } else {
                            val next = resizeHFloat + deltaSigned
                            resizeHFloat = when {
                                next < minH -> minH - (minH - next) * 0.35f
                                next > maxH -> maxH + (next - maxH) * 0.35f
                                else -> next
                            }
                        }
                    },
                    onResizeEnd = {
                        val unitWpx = currentUnitWpx()
                        val wideW = currentWideW()
                        val colSpan = if (resizeWFloat > (unitWpx + wideW) / 2f) 2 else 1
                        val rowSpan = if (resizeHFloat > (unitHpx + tallH) / 2f) 2 else 1
                        val finalColSpan = maxOf(minColSpan, colSpan)
                        val target = BentoCardSize.of(finalColSpan, rowSpan)
                        val finalTarget = if (target in spec.supportedSizes) target else cell.entry.size
                        val targetW = if (finalTarget.colSpan == 1) unitWpx.toFloat() else wideW.toFloat()
                        val targetH = if (finalTarget.rowSpan == 1) unitHpx.toFloat() else tallH.toFloat()

                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        animScope.launch {
                            val startW = resizeWFloat
                            val startH = resizeHFloat
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) { progress, _ ->
                                resizeWFloat = startW + (targetW - startW) * progress
                                resizeHFloat = startH + (targetH - startH) * progress
                            }
                            val nextCards = applyResize(
                                cards = currentCards,
                                cardId = cardId,
                                newSize = finalTarget,
                                handle = activeHandle,
                                cells = cells,
                                supportsFullWidth = { id -> specFor(id).supportsFullWidth }
                            )
                            val normalizedNext = CardLayoutCodec.normalizeFirstCard(
                                nextCards,
                                currentCards.map { specFor(it.id) }
                            )
                            localLayoutOverride = normalizedNext
                            if (onUpdateLayout != null) {
                                onUpdateLayout(normalizedNext)
                            } else if (finalTarget != cell.entry.size) {
                                onSetCardSize(cardId, finalTarget)
                            }
                            resizingId = null
                            activeHandle = null
                        }
                    },
                    onResizeCancel = {
                        val baseW = resizeBaseW
                        val baseH = resizeBaseH
                        if (resizingId != null && (resizeWFloat != baseW || resizeHFloat != baseH)) {
                            val startW = resizeWFloat
                            val startH = resizeHFloat
                            animScope.launch {
                                animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) { progress, _ ->
                                    resizeWFloat = startW + (baseW - startW) * progress
                                    resizeHFloat = startH + (baseH - startH) * progress
                                }
                                resizingId = null
                                activeHandle = null
                            }
                        } else {
                            resizingId = null
                            activeHandle = null
                        }
                    },
                    onResizeTap = { handle ->
                        if (resizingId == null) {
                            val unitWpx = currentUnitWpx()
                            val wideW = currentWideW()
                            val axis = computeAxisResizeOptions(cell.entry.size, spec, isFirstCard)
                            val target = if (handle.isHorizontal) axis.horizontalTarget else axis.verticalTarget
                            if (target != null && target != cell.entry.size) {
                                val baseW = if (cell.colSpan == 1) unitWpx.toFloat() else wideW.toFloat()
                                val baseH = if (cell.rowSpan == 1) unitHpx.toFloat() else tallH.toFloat()
                                val targetW = if (target.colSpan == 1) unitWpx.toFloat() else wideW.toFloat()
                                val targetH = if (target.rowSpan == 1) unitHpx.toFloat() else tallH.toFloat()

                                activeHandle = handle
                                resizeBaseW = baseW
                                resizeBaseH = baseH
                                resizeWFloat = baseW
                                resizeHFloat = baseH
                                resizingId = cardId
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                animScope.launch {
                                    animate(
                                        initialValue = 0f,
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    ) { progress, _ ->
                                        resizeWFloat = baseW + (targetW - baseW) * progress
                                        resizeHFloat = baseH + (targetH - baseH) * progress
                                    }
                                    val nextCards = applyResize(
                                        cards = currentCards,
                                        cardId = cardId,
                                        newSize = target,
                                        handle = handle,
                                        cells = cells,
                                        supportsFullWidth = { id -> specFor(id).supportsFullWidth }
                                    )
                                    val normalizedNext = CardLayoutCodec.normalizeFirstCard(
                                        nextCards,
                                        currentCards.map { specFor(it.id) }
                                    )
                                    localLayoutOverride = normalizedNext
                                    if (onUpdateLayout != null) {
                                        onUpdateLayout(normalizedNext)
                                    } else {
                                        onSetCardSize(cardId, target)
                                    }
                                    resizingId = null
                                    activeHandle = null
                                }
                            }
                        }
                    },
                    onHide = { onHideCard(cardId) },
                    onTarget = { target -> onTarget(cardId, target) }
                )
            }
        }
    }
}

/**
 * 贴边缩放圆点：视觉上被卡片边框一分为二，支持拖动拉伸与轻点一步切换档位。
 */
@Composable
private fun ResizeDot(
    handle: ResizeHandle,
    onTap: () -> Unit,
    onStart: () -> Unit,
    onDelta: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = CampusTheme.palette
    val touchSize = 36.dp
    val dotSize = 14.dp
    val horizontal = handle.isHorizontal
    val growSign = handle.growSign

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnDelta by rememberUpdatedState(onDelta)
    val currentOnEnd by rememberUpdatedState(onEnd)
    val currentOnCancel by rememberUpdatedState(onCancel)

    Box(
        modifier = Modifier
            .size(touchSize)
            .systemGestureExclusion()
            .semantics {
                contentDescription = handle.description
            }
            .pointerInput(handle) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val touchSlop = viewConfiguration.touchSlop
                    var dragStarted = false
                    var totalAxisDelta = 0f
                    var lastPos = down.position
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            if (change.isConsumed) {
                                cancelled = true
                            } else {
                                change.consume()
                            }
                            break
                        }
                        val pos = change.position
                        val step = pos - lastPos
                        lastPos = pos
                        val axisStep = if (horizontal) step.x else step.y
                        if (!dragStarted) {
                            totalAxisDelta += axisStep
                            if (abs(totalAxisDelta) > touchSlop || (pos - down.position).getDistance() > touchSlop) {
                                dragStarted = true
                                change.consume()
                                currentOnStart()
                                currentOnDelta(totalAxisDelta * growSign)
                            }
                        } else {
                            change.consume()
                            currentOnDelta(axisStep * growSign)
                        }
                    }
                    if (dragStarted) {
                        if (cancelled) currentOnCancel() else currentOnEnd()
                    } else if (!cancelled) {
                        currentOnTap()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(dotSize)
                .background(palette.surface, CircleShape)
                .border(2.dp, palette.water, CircleShape)
        )
    }
}

@Composable
private fun InteractiveBentoCard(
    entry: CardLayoutEntry,
    entranceIndex: Int,
    glance: GlanceModel,
    spec: CardSpec,
    col: Int,
    row: Int,
    unitWProvider: () -> Int,
    gapPx: Int,
    unitHpx: Int,
    isFirstCard: Boolean,
    trackBounds: Boolean,
    effectiveSize: BentoCardSize,
    modifier: Modifier,
    isEditMode: Boolean,
    isDragging: Boolean,
    isResizing: Boolean,
    isDropTarget: Boolean,
    dragOffsetProvider: () -> Offset,
    onBoundsChanged: (Rect) -> Unit,
    onTap: () -> Unit,
    onExitEditMode: () -> Unit,
    onLongPressWake: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onResizeStart: (ResizeHandle) -> Unit,
    onResizeDelta: (Float) -> Unit,
    onResizeEnd: () -> Unit,
    onResizeCancel: () -> Unit,
    onResizeTap: (ResizeHandle) -> Unit,
    onHide: () -> Unit,
    onTarget: (GlanceTarget) -> Unit
) {
    val palette = CampusTheme.palette

    val jiggleAngleState = rememberJiggleAngle(isEditMode, entry.id)

    // 按下反馈：卡片自己就是可点区域，缩一点点比涟漪更「跟手」
    var pressed by remember { mutableStateOf(false) }

    val cardScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.04f
            isEditMode -> 0.985f
            pressed -> 0.975f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cardScale"
    )

    // 入场：第一帧 alpha=0、下沉 10dp，按 entranceIndex 错峰上浮。只播一次。
    val entrance = remember { Animatable(0f) }
    val risePx = with(LocalDensity.current) { 10.dp.toPx() }
    LaunchedEffect(Unit) {
        delay((entranceIndex.coerceIn(0, 8) * 40).toLong())
        entrance.animateTo(1f, tween(durationMillis = 260, easing = LinearOutSlowInEasing))
    }


    // 手势分离：非编辑态不消费滑动，编辑态长按后跟手拖动
    // 关键：key 必须包含 isEditMode，否则进入编辑态时 Compose 不会重启手势块，导致未换位的卡片无法拖动！
    val gestureModifier = if (!isEditMode) {
        Modifier.pointerInput(entry.id, isEditMode) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                    }
                },
                onTap = { onTap() },
                onLongPress = { onLongPressWake() }
            )
        }
    } else {
        Modifier
            .pointerInput(entry.id, isEditMode) {
                detectTapGestures(
                    onTap = { onExitEditMode() }
                )
            }
            .pointerInput(entry.id, isEditMode) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                )
            }
    }
    val animCol by animateFloatAsState(
        targetValue = col.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "animCol_${entry.id}"
    )
    val animRow by animateFloatAsState(
        targetValue = row.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "animRow_${entry.id}"
    )

    val boundsModifier = if (trackBounds) {
        Modifier.onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .zIndex(if (isDragging || isResizing) 100f else 1f)
            .then(boundsModifier)
            .graphicsLayer {
                val shiftX = when {
                    isDragging -> dragOffsetProvider().x
                    isResizing -> 0f
                    else -> (animCol - col) * (unitWProvider() + gapPx)
                }
                val shiftY = when {
                    isDragging -> dragOffsetProvider().y
                    isResizing -> 0f
                    else -> (animRow - row) * (unitHpx + gapPx)
                }
                translationX = shiftX
                translationY = shiftY + (1f - entrance.value) * risePx
                scaleX = cardScale
                scaleY = cardScale
                alpha = entrance.value
                rotationZ = if (isEditMode && !isDragging) jiggleAngleState.value else 0f
            }
            .then(gestureModifier)
    ) {
        val cardShape = if (effectiveSize == BentoCardSize.HERO_2X2) {
            CampusTokens.Shapes.large
        } else {
            CampusTokens.Shapes.medium
        }
        Card(
            modifier = Modifier
                .fillMaxSize()
                // 阴影画在裁剪之前：clipToBounds 在链上更靠后，只裁内容不裁投影。
                .cardDepth(
                    shape = cardShape,
                    raised = isDragging || isDropTarget || effectiveSize == BentoCardSize.HERO_2X2
                )
                .clipToBounds(),
            shape = cardShape,
            colors = CardDefaults.cardColors(
                containerColor = if (isDropTarget) palette.waterSoft else palette.surface
            ),
            border = BorderStroke(
                width = if (isDragging || isDropTarget) 2.dp else if (isEditMode) 1.2.dp else 1.dp,
                color = when {
                    isDragging || isDropTarget -> palette.water
                    isEditMode -> palette.water.copy(alpha = 0.5f)
                    else -> palette.line.copy(alpha = CampusTokens.Depth.borderAlpha)
                }
            )
        ) {
            GlanceCard(
                model = glance,
                spec = spec,
                size = effectiveSize,
                onTarget = onTarget
            )
        }

        val editPopEnter = scaleIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ) + fadeIn(tween(150))
        val editPopExit = scaleOut(tween(120)) + fadeOut(tween(120))

        // 移除按钮：视觉维持 24dp，点击热区扩至 36dp（对齐 minTouch）
        AnimatedVisibility(
            visible = isEditMode,
            enter = editPopEnter,
            exit = editPopExit,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .semantics { contentDescription = "从首页移除 ${spec.title}" }
                    .pointerInput(entry.id) {
                        detectTapGestures { onHide() }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(palette.surface, CircleShape)
                        .border(1.dp, palette.line, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "×", color = palette.danger, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        val axis = remember(entry.size, spec, isFirstCard) {
            computeAxisResizeOptions(
                currentSize = entry.size,
                spec = spec,
                isFirstCard = isFirstCard
            )
        }
        val canGrowH = entry.size.colSpan == 1 && axis.horizontalTarget?.colSpan == 2
        val canShrinkH = entry.size.colSpan == 2 && axis.horizontalTarget?.colSpan == 1
        val canGrowV = entry.size.rowSpan == 1 && axis.verticalTarget?.rowSpan == 2
        val canShrinkV = entry.size.rowSpan == 2 && axis.verticalTarget?.rowSpan == 1

        val showStart = isEditMode && ((canGrowH && col == 1) || canShrinkH)
        val showEnd = isEditMode && ((canGrowH && col == 0) || canShrinkH)
        val showTop = isEditMode && ((canGrowV && row > 0) || canShrinkV)
        val showBottom = isEditMode && (canGrowV || canShrinkV)

        AnimatedResizeDot(
            visible = showTop,
            handle = ResizeHandle.TOP,
            onTap = { onResizeTap(ResizeHandle.TOP) },
            onStart = { onResizeStart(ResizeHandle.TOP) },
            onDelta = onResizeDelta,
            onEnd = onResizeEnd,
            onCancel = onResizeCancel
        )
        AnimatedResizeDot(
            visible = showBottom,
            handle = ResizeHandle.BOTTOM,
            onTap = { onResizeTap(ResizeHandle.BOTTOM) },
            onStart = { onResizeStart(ResizeHandle.BOTTOM) },
            onDelta = onResizeDelta,
            onEnd = onResizeEnd,
            onCancel = onResizeCancel
        )
        AnimatedResizeDot(
            visible = showStart,
            handle = ResizeHandle.START,
            onTap = { onResizeTap(ResizeHandle.START) },
            onStart = { onResizeStart(ResizeHandle.START) },
            onDelta = onResizeDelta,
            onEnd = onResizeEnd,
            onCancel = onResizeCancel
        )
        AnimatedResizeDot(
            visible = showEnd,
            handle = ResizeHandle.END,
            onTap = { onResizeTap(ResizeHandle.END) },
            onStart = { onResizeStart(ResizeHandle.END) },
            onDelta = onResizeDelta,
            onEnd = onResizeEnd,
            onCancel = onResizeCancel
        )
    }
}

@Composable
private fun BoxScope.AnimatedResizeDot(
    visible: Boolean,
    handle: ResizeHandle,
    onTap: () -> Unit,
    onStart: () -> Unit,
    onDelta: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit
) {
    val touchSize = 36.dp
    val halfTouch = touchSize / 2
    val horizontal = handle.isHorizontal
    val growSign = handle.growSign
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ) + fadeIn(tween(150)),
        exit = scaleOut(tween(120)) + fadeOut(tween(120)),
        modifier = Modifier
            .align(handle.alignment)
            .offset(
                x = if (horizontal) halfTouch * growSign else 0.dp,
                y = if (horizontal) 0.dp else halfTouch * growSign
            )
    ) {
        ResizeDot(
            handle = handle,
            onTap = onTap,
            onStart = onStart,
            onDelta = onDelta,
            onEnd = onEnd,
            onCancel = onCancel
        )
    }
}

/** 只在编辑态创建无限动画；按卡片 id 错开初始相位，并在 graphicsLayer 内读取避免逐帧重组。 */
@Composable
private fun rememberJiggleAngle(enabled: Boolean, id: String): State<Float> {
    if (!enabled) return remember { mutableFloatStateOf(0f) }
    val phaseOffsetMs = remember(id) { abs(id.hashCode()) % 380 }
    val transition = rememberInfiniteTransition(label = "jiggle_$id")
    return transition.animateFloat(
        initialValue = -0.75f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(190),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(phaseOffsetMs)
        ),
        label = "jiggleAngle"
    )
}
