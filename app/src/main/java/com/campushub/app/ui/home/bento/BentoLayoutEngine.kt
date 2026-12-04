package com.campushub.app.ui.home.bento

import com.campushub.app.core.plugin.BentoCardSize
import com.campushub.app.core.plugin.CardSpec
import com.campushub.app.core.settings.CardLayoutCodec
import com.campushub.app.core.settings.CardLayoutEntry

/**
 * 便当盒网格单元：2 列 × N 行，支持 1×1 / 2×1(横) / 1×2(竖) / 2×2 四档跨度。
 */
internal data class BentoCell(
    val entry: CardLayoutEntry,
    val row: Int,
    val col: Int,
    val colSpan: Int,
    val rowSpan: Int
)

/** 卡片边缘的缩放手柄方位。 */
internal enum class ResizeHandle {
    TOP, BOTTOM, START, END;

    val isHorizontal: Boolean get() = this == START || this == END
    val growSign: Float get() = if (this == TOP || this == START) -1f else 1f
}

/** 卡片当前档位下沿横/纵单轴拉伸或收缩后的合法目标档位（null 表示该轴不可调）。 */
internal data class AxisResizeOptions(
    val horizontalTarget: BentoCardSize?,
    val verticalTarget: BentoCardSize?
)

/**
 * 严格按 `spec.supportedSizes` 计算单轴缩放目标，避免把支持尺寸误当作「列集合 × 行集合」笛卡尔积。
 * 首卡且支持整宽时不允许横向缩到 1 列。
 */
internal fun computeAxisResizeOptions(
    currentSize: BentoCardSize,
    spec: CardSpec,
    isFirstCard: Boolean
): AxisResizeOptions {
    val curCol = currentSize.colSpan
    val curRow = currentSize.rowSpan
    val altCol = if (curCol == 1) 2 else 1
    val altRow = if (curRow == 1) 2 else 1

    val hCandidate = BentoCardSize.of(altCol, curRow)
    val horizontalTarget = if (
        hCandidate in spec.supportedSizes &&
        !(isFirstCard && altCol == 1 && spec.supportsFullWidth)
    ) {
        hCandidate
    } else {
        null
    }

    val vCandidate = BentoCardSize.of(curCol, altRow)
    val verticalTarget = if (vCandidate in spec.supportedSizes) {
        vCandidate
    } else {
        null
    }

    return AxisResizeOptions(horizontalTarget = horizontalTarget, verticalTarget = verticalTarget)
}

/**
 * 校验将 [fromId] 拖到 [toId] 位置后是否合法：
 * 若网格中存在支持整宽的卡，则禁止换位后把不支持整宽（如 `1×1` 专属）的卡放到首位。
 */
internal fun canSwapCards(
    cards: List<CardLayoutEntry>,
    fromId: String,
    toId: String,
    supportsFullWidth: (String) -> Boolean
): Boolean {
    if (fromId == toId) return false
    val fromIdx = cards.indexOfFirst { it.id == fromId }
    val toIdx = cards.indexOfFirst { it.id == toId }
    if (fromIdx < 0 || toIdx < 0) return false

    val simulated = cards.toMutableList()
    val moved = simulated.removeAt(fromIdx)
    simulated.add(toIdx, moved)

    val newFirst = simulated.firstOrNull() ?: return true
    val hasAnyFullWidth = simulated.any { supportsFullWidth(it.id) }
    return supportsFullWidth(newFirst.id) || !hasAnyFullWidth
}

/**
 * 贪心装箱：按顺序在 2 列网格中寻找第一个可容纳的槽位。
 * 横跨(2×1)与竖跨(1×2)共同参与占位，因此不会出现重叠或空洞。
 *
 * 算法来自旧 `BentoWidgetGrid`（已验证），此处只把输入从 `BentoCardItem` 换成
 * [CardLayoutEntry]：布局只关心 id 与尺寸。
 */
internal fun layoutBentoGrid(
    cards: List<CardLayoutEntry>,
    specFor: ((String) -> CardSpec)? = null
): List<BentoCell> {
    val occupied = mutableListOf<BooleanArray>()

    fun ensure(rows: Int) {
        while (occupied.size < rows) occupied.add(BooleanArray(2))
    }

    fun fits(row: Int, col: Int, cs: Int, rs: Int): Boolean {
        if (col + cs > 2) return false
        ensure(row + rs)
        for (r in row until row + rs) {
            for (c in col until col + cs) {
                if (occupied[r][c]) return false
            }
        }
        return true
    }

    val out = mutableListOf<BentoCell>()
    cards.forEachIndexed { index, raw ->
        val spec = specFor?.invoke(raw.id)
        val safeRaw = if (spec != null) {
            val clamped = spec.clampSize(raw.size)
            if (clamped == raw.size) raw else raw.copy(size = clamped)
        } else {
            raw
        }
        // 网格里的第一张卡尽量整宽（≥2×1）：桌宠趴在它上沿，它也是首页主操作区。
        // 若传入了 spec 且该卡不支持整宽（如 1×1 专属卡），绝不强造不支持的尺寸。
        val card = if (index == 0 && safeRaw.size.colSpan < 2) {
            val promoted = if (spec != null) {
                CardLayoutCodec.promoteToFullWidth(safeRaw.size, spec)
            } else {
                BentoCardSize.of(2, safeRaw.size.rowSpan)
            }
            if (promoted != null) safeRaw.copy(size = promoted) else safeRaw
        } else {
            safeRaw
        }
        val cs = card.size.colSpan
        val rs = card.size.rowSpan
        var row = 0
        while (true) {
            var placed = false
            for (col in 0..(2 - cs)) {
                if (fits(row, col, cs, rs)) {
                    for (r in row until row + rs) {
                        for (c in col until col + cs) occupied[r][c] = true
                    }
                    out.add(BentoCell(card, row, col, cs, rs))
                    placed = true
                    break
                }
            }
            if (placed) break
            row++
        }
    }
    return compactHoles(out)
}

/**
 * 空洞压缩：把后续的 1×1 卡片上提到空洞位置，
 * 避免竖跨卡片旁留下整块空白（如 1×2 卡片右侧的空格）。
 */
internal fun compactHoles(source: List<BentoCell>): List<BentoCell> {
    val cells = source.toMutableList()
    repeat(24) {
        val occupied = mutableSetOf<Pair<Int, Int>>()
        cells.forEach { cell ->
            for (r in cell.row until cell.row + cell.rowSpan) {
                for (c in cell.col until cell.col + cell.colSpan) occupied.add(r to c)
            }
        }
        val maxRow = cells.maxOfOrNull { it.row + it.rowSpan } ?: return cells
        var moved = false
        outer@ for (row in 0 until maxRow) {
            for (col in 0..1) {
                if (occupied.contains(row to col)) continue
                val index = cells.indexOfFirst {
                    it.colSpan == 1 && it.rowSpan == 1 && it.row > row
                }
                if (index >= 0) {
                    val target = cells[index]
                    cells[index] = target.copy(row = row, col = col)
                    moved = true
                    break@outer
                }
            }
        }
        if (!moved) return cells
    }
    return cells
}

/**
 * 流式推挤（Auto Push & Reflow）：
 * 当卡片向左或向上扩展时，它抢占左侧或上方的槽位，将原先在该槽位的卡片顺推向后排。
 * 常规（向右/向下）扩展时，由 [layoutBentoGrid] 的贪心装箱自然将后方卡片下推。
 */
internal fun applyResize(
    cards: List<CardLayoutEntry>,
    cardId: String,
    newSize: BentoCardSize,
    handle: ResizeHandle?,
    cells: List<BentoCell>,
    supportsFullWidth: (String) -> Boolean = { true }
): List<CardLayoutEntry> {
    val cell = cells.firstOrNull { it.entry.id == cardId } ?: return cards
    val currentSize = cell.entry.size
    if (newSize == currentSize) return cards

    val list = cards.toMutableList()
    val fromIdx = list.indexOfFirst { it.id == cardId }
    if (fromIdx < 0) return cards

    // 向左拉大且在右列 (col == 1)：移到原左侧卡片之前，抢占整行并将左卡下推
    if (handle == ResizeHandle.START && newSize.colSpan > currentSize.colSpan && cell.col == 1) {
        val leftNeighbor = cells.firstOrNull { it.row == cell.row && it.col == 0 }
        if (leftNeighbor != null) {
            val leftIdx = list.indexOfFirst { it.id == leftNeighbor.entry.id }
            if (leftIdx in list.indices && leftIdx < fromIdx) {
                val item = list.removeAt(fromIdx)
                list.add(leftIdx, item.copy(size = newSize))
                return list
            }
        }
    }

    // 向上拉大且不在首行：移到原上方卡片之前，抢占上方行并将上卡下推。
    // 若目标位是 index 0，仅允许支持整宽的卡片顶替首位，避免把 1 列专属卡推到首卡。
    if (handle == ResizeHandle.TOP && newSize.rowSpan > currentSize.rowSpan && cell.row > 0) {
        val topNeighbor = cells.firstOrNull {
            (it.col == cell.col || it.colSpan == 2 || cell.colSpan == 2) &&
                it.row + it.rowSpan - 1 == cell.row - 1
        }
        if (topNeighbor != null) {
            val topIdx = list.indexOfFirst { it.id == topNeighbor.entry.id }
            if (topIdx in list.indices && topIdx < fromIdx && (topIdx > 0 || supportsFullWidth(cardId))) {
                val item = list.removeAt(fromIdx)
                list.add(topIdx, item.copy(size = newSize))
                return list
            }
        }
    }

    list[fromIdx] = list[fromIdx].copy(size = newSize)
    return list
}
