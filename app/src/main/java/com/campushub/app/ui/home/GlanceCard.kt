package com.campushub.app.ui.home

import android.content.res.Configuration
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campushub.app.core.plugin.ActionIcon
import com.campushub.app.core.plugin.ActionStyle
import com.campushub.app.core.plugin.BentoCardSize
import com.campushub.app.core.plugin.CardSpec
import com.campushub.app.core.plugin.CardState
import com.campushub.app.core.plugin.GlanceAction
import com.campushub.app.core.plugin.GlanceDetail
import com.campushub.app.core.plugin.GlanceLayoutRules
import com.campushub.app.core.plugin.GlanceModel
import com.campushub.app.core.plugin.GlanceOption
import com.campushub.app.core.plugin.GlanceSlot
import com.campushub.app.core.plugin.GlanceSwitcher
import com.campushub.app.core.plugin.GlanceTarget
import com.campushub.app.core.plugin.PluginAccent
import com.campushub.app.ui.components.ButtonSize
import com.campushub.app.ui.components.CampusButton
import com.campushub.app.ui.components.CampusOptionSheet
import com.campushub.app.ui.components.ChipTone
import com.campushub.app.ui.components.IconGlyph
import com.campushub.app.ui.components.LocalLargeFont
import com.campushub.app.ui.components.StatusChip
import com.campushub.app.ui.components.WaterDroplet
import com.campushub.app.ui.components.clickableNoIndication
import com.campushub.app.ui.components.color
import com.campushub.app.ui.components.pressScale
import com.campushub.app.ui.components.soft
import com.campushub.app.ui.theme.CampusHubTheme
import com.campushub.app.ui.theme.CampusSurfaces.cardDepth
import com.campushub.app.ui.theme.CampusSurfaces.pageBackground
import com.campushub.app.ui.theme.CampusTheme
import com.campushub.app.ui.theme.CampusTokens
import kotlin.math.hypot

/**
 * 一张便当盒卡片的渲染器。
 *
 * 插件只提供 [GlanceModel]（数据），这里按档位与状态统一渲染四套差异化版式：
 * - `1×1`（紧凑三件套）：图标标题 + 紧凑读数/摘要 + 单手主动作按钮；
 * - `2×1`（横向分栏条）：单行紧凑头部 + 左读数副标 / 右动作按钮或指标；
 * - `1×2`（窄竖列表流）：纯标题头 + 读数 + 最多 4 条上下堆叠明细；
 * - `2×2`（旗舰仪表盘）：完整头部 + 34sp 大读数 + 浅底结构化面板 + 整宽底栏。
 *
 * 槽位可见性由 [GlanceLayoutRules] 决定，内容放不下就整块隐藏，不压缩、不换行。
 */
@Composable
fun GlanceCard(
    model: GlanceModel,
    spec: CardSpec,
    size: BentoCardSize,
    onTarget: (GlanceTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = CampusTheme.palette
    val largeFont = LocalLargeFont.current
    var switcherOpen by remember { mutableStateOf(false) }
    var chipPickerOpen by remember { mutableStateOf(false) }
    val slots = GlanceLayoutRules.visibleSlots(size, largeFont)
    val accent = spec.accent.color()
    val cornerDp = if (size == BentoCardSize.HERO_2X2) 20.dp else 16.dp
    val borderShape = if (size == BentoCardSize.HERO_2X2) {
        CampusTokens.Shapes.large
    } else {
        CampusTokens.Shapes.medium
    }

    // 出水中：竖向渐变（浅强调色 → 白），与设计 `linear-gradient(180deg,#F2F8FD,#FFF)` 一致。
    // 状态切换做颜色过渡而不是硬切：idle → running → error 时底色渐变过去。
    val tintSpec = tween<Color>(
        durationMillis = CampusTokens.Motion.stateTintMs.toInt(),
        easing = FastOutSlowInEasing
    )
    val tintTopState = animateColorAsState(
        targetValue = when (model.state) {
            CardState.RUNNING -> spec.accent.soft().copy(alpha = 0.55f)
            CardState.ERROR -> palette.dangerSoft
            // 同色相、零透明度：从透明黑过渡会让中间帧发灰
            else -> spec.accent.soft().copy(alpha = 0f)
        },
        animationSpec = tintSpec,
        label = "glanceTintTop"
    )
    val tintBottomState = animateColorAsState(
        targetValue = when (model.state) {
            CardState.RUNNING -> palette.surface
            CardState.ERROR -> palette.dangerSoft
            else -> palette.surface.copy(alpha = 0f)
        },
        animationSpec = tintSpec,
        label = "glanceTintBottom"
    )
    val borderModifier = when (model.state) {
        CardState.RUNNING -> Modifier.runningBand(spec.accent.color(), cornerDp)
        CardState.ERROR -> Modifier.border(1.dp, palette.danger, borderShape)
        else -> Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val cornerRadius = CornerRadius(cornerDp.toPx())
                var lastTop = Color.Unspecified
                var lastBottom = Color.Unspecified
                var cachedBrush: Brush? = null
                onDrawBehind {
                    val top = tintTopState.value
                    val bottom = tintBottomState.value
                    if (top.alpha == 0f && bottom.alpha == 0f) return@onDrawBehind
                    if (top != lastTop || bottom != lastBottom || cachedBrush == null) {
                        lastTop = top
                        lastBottom = bottom
                        cachedBrush = Brush.verticalGradient(listOf(top, bottom))
                    }
                    drawRoundRect(
                        brush = cachedBrush!!,
                        cornerRadius = cornerRadius
                    )
                }
            }
            .then(borderModifier)
    ) {
        Crossfade(
            targetState = size,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            label = "glanceSizeCrossfade"
        ) { targetSize ->
            val targetSlots = GlanceLayoutRules.visibleSlots(targetSize, largeFont)
            when (targetSize) {
                BentoCardSize.COMPACT_1X1 -> Compact1x1Content(
                    model = model,
                    spec = spec,
                    accent = accent,
                    slots = targetSlots,
                    largeFont = largeFont,
                    onTarget = onTarget
                )
                BentoCardSize.EXPANDED_2X1 -> Expanded2x1Content(
                    model = model,
                    spec = spec,
                    accent = accent,
                    slots = targetSlots,
                    largeFont = largeFont,
                    onOpenSwitcher = { switcherOpen = true },
                    onOpenChipPicker = { chipPickerOpen = true },
                    onTarget = onTarget
                )
                BentoCardSize.TALL_1X2 -> Tall1x2Content(
                    model = model,
                    spec = spec,
                    accent = accent,
                    slots = targetSlots,
                    largeFont = largeFont,
                    onOpenChipPicker = { chipPickerOpen = true },
                    onTarget = onTarget
                )
                BentoCardSize.HERO_2X2 -> Hero2x2Content(
                    model = model,
                    spec = spec,
                    accent = accent,
                    slots = targetSlots,
                    largeFont = largeFont,
                    onOpenSwitcher = { switcherOpen = true },
                    onOpenChipPicker = { chipPickerOpen = true },
                    onTarget = onTarget
                )
            }
        }
    }

    // 头部下拉：直接列出全部水机，点哪个切哪个
    val switcher = model.switcher
    if (switcher != null && switcherOpen) {
        CampusOptionSheet(
            title = switcher.title,
            items = switcher.options,
            itemTitle = { it.label },
            itemSubtitle = { if (it.selected) "当前使用" else null },
            itemTrailing = { option ->
                if (option.selected) {
                    StatusChip(text = "当前", tone = ChipTone.TINT, accent = spec.accent)
                }
            },
            onSelect = { option ->
                switcherOpen = false
                if (!option.selected) {
                    onTarget(GlanceTarget.Command(switcher.commandId, option.id))
                }
            },
            onDismiss = { switcherOpen = false }
        )
    }

    // 状态 chip 单选（如「启动延时秒数」）：点 chip 直接弹出，选中即回传命令
    val chipPicker = model.chipPicker
    if (chipPicker != null && chipPickerOpen) {
        CampusOptionSheet(
            title = chipPicker.title,
            items = chipPicker.options,
            itemTitle = { it.label },
            itemSubtitle = { if (it.selected) "当前" else null },
            itemTrailing = { option ->
                if (option.selected) {
                    StatusChip(text = "当前", tone = ChipTone.TINT, accent = spec.accent)
                }
            },
            onSelect = { option ->
                chipPickerOpen = false
                if (!option.selected) {
                    onTarget(GlanceTarget.Command(chipPicker.commandId, option.id))
                }
            },
            onDismiss = { chipPickerOpen = false }
        )
    }
}

/**
 * 1×1 紧凑三件套：
 * - 动作卡：标题 + 紧凑读数（无有效读数时显示状态短语）+ 单手按钮；正常态隐藏 sub/chip/serviceLabel/switcher。
 * - 信息卡：标题 + 紧凑读数 + 1~2 行摘要（`compactSub ?: sub ?: chip`）。
 * - ERROR 态始终显式呈现错误说明（兜底 `chip` / `"异常"`），绝不静默。
 */
@Composable
private fun Compact1x1Content(
    model: GlanceModel,
    spec: CardSpec,
    accent: Color,
    slots: Set<GlanceSlot>,
    largeFont: Boolean,
    onTarget: (GlanceTarget) -> Unit
) {
    val palette = CampusTheme.palette
    val action = if (GlanceSlot.ACTION in slots) model.action else null
    val hasAction = action != null
    val hasReadout = !model.readout.isNullOrBlank() && model.readout != "—"
    val compactUnit = compactReadoutUnit(model.readoutUnit)
    val compactSummary = model.compactSub ?: model.sub ?: model.chip
    val isError = model.state == CardState.ERROR

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // 头部：仅图标 + 标题（隐藏 switcher ▾、serviceLabel、chip、headerLink）
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconGlyph(glyph = spec.iconGlyph, accent = spec.accent, size = 24.dp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = model.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(if (isError && hasAction) 6.dp else 8.dp))

        if (action != null) {
            if (hasReadout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    AnimatedReadoutText(
                        raw = model.readout,
                        color = if (isError) palette.danger else accent,
                        fontSize = if (largeFont) 18.sp else 20.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!compactUnit.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = compactUnit,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isError) {
                    Text(
                        text = compactSummary ?: "异常",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.danger,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            } else {
                val statusText = compactSummary ?: if (isError) "异常" else null
                if (!statusText.isNullOrBlank()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isError) palette.danger else palette.ink2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            val buttonLabel = model.compactActionLabel ?: action.label
            val showIcon = action.icon == ActionIcon.DROPLET && buttonLabel.length <= 4 && !largeFont
            CompactCardButton(
                label = buttonLabel,
                onClick = { onTarget(action.target) },
                style = action.style,
                loading = action.busy,
                leadingIcon = if (showIcon) WaterDroplet else null,
                rippleLeadingIcon = showIcon && model.state == CardState.RUNNING,
                height = if (largeFont) 44.dp else 36.dp,
                horizontalPadding = 10.dp,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            // 非动作信息卡：标题 + 紧凑读数 + 1~2 行摘要
            if (hasReadout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    AnimatedReadoutText(
                        raw = model.readout,
                        color = if (isError) palette.danger else accent,
                        fontSize = if (largeFont) 18.sp else 20.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!compactUnit.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = compactUnit,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                val summary = compactSummary ?: if (isError) "异常" else null
                if ((GlanceSlot.SUB in slots || isError) && !summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) palette.danger else palette.ink2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
                val summary = compactSummary ?: if (isError) "异常" else "—"
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (isError) palette.danger else palette.ink2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 2×1 横向分栏条（inner H = 124dp）：
 * - 顶部单行紧凑头（无 `serviceLabel` 叠行，紧凑 `headerLink` 不撑高到 36dp）。
 * - 底部左右分栏：左侧读数 + 单位 + 1 行副标/进度条；右侧紧凑动作按钮或最多 2 条右对齐明细/文字链。
 */
@Composable
private fun Expanded2x1Content(
    model: GlanceModel,
    spec: CardSpec,
    accent: Color,
    slots: Set<GlanceSlot>,
    largeFont: Boolean,
    onOpenSwitcher: () -> Unit,
    onOpenChipPicker: () -> Unit,
    onTarget: (GlanceTarget) -> Unit
) {
    val palette = CampusTheme.palette
    val isError = model.state == CardState.ERROR

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(CampusTokens.Space.cardPadding)
    ) {
        // 顶部单行紧凑头
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconGlyph(glyph = spec.iconGlyph, accent = spec.accent, size = 26.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (model.switcher != null) {
                            Modifier.clickableNoIndication(onOpenSwitcher)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (model.switcher != null) {
                    Text(
                        text = "▾",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.ink3,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
            if (GlanceSlot.HEADER_LINK in slots) {
                model.headerLink?.let { link ->
                    Spacer(modifier = Modifier.width(6.dp))
                    CompactCardLink(
                        label = link.label,
                        onClick = { onTarget(link.target) }
                    )
                }
            }
            if (GlanceSlot.CHIP in slots && !model.chip.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
                GlanceStatusChip(
                    model = model,
                    accent = spec.accent,
                    onOpenChipPicker = onOpenChipPicker
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(6.dp))

        // 底部左右分栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 左栏：读数 + 单位 + 1 行副标 + 可选进度条
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    AnimatedReadoutText(
                        raw = model.readout,
                        color = if (isError) palette.danger else accent,
                        fontSize = if (largeFont) 22.sp else 26.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!model.readoutUnit.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = model.readoutUnit,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
                val subText = if (GlanceSlot.SUB in slots) {
                    model.sub ?: if (isError) model.chip else null
                } else if (isError) {
                    model.sub ?: model.chip
                } else {
                    null
                }
                if (!subText.isNullOrBlank()) {
                    Text(
                        text = subText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) palette.danger else palette.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                if (GlanceSlot.PROGRESS in slots && model.progress != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ProgressBar(progress = model.progress, color = accent)
                }
            }

            // 右栏：动作按钮 或 最多 2 条右对齐明细 + 文字链
            val action = if (GlanceSlot.ACTION in slots) model.action else null
            if (action != null) {
                CompactCardButton(
                    label = action.label,
                    onClick = { onTarget(action.target) },
                    style = action.style,
                    loading = action.busy,
                    leadingIcon = if (action.icon == ActionIcon.DROPLET) WaterDroplet else null,
                    rippleLeadingIcon = action.icon == ActionIcon.DROPLET && model.state == CardState.RUNNING,
                    height = if (largeFont) 44.dp else 38.dp,
                    horizontalPadding = 14.dp,
                    modifier = Modifier.widthIn(min = 84.dp, max = 152.dp)
                )
            } else {
                val details = if (GlanceSlot.DETAILS in slots) {
                    model.details.take(GlanceLayoutRules.maxDetails(BentoCardSize.EXPANDED_2X1))
                } else {
                    emptyList()
                }
                val link = if (GlanceSlot.LINK in slots) model.link else null
                if (details.isNotEmpty() || link != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.widthIn(max = 156.dp)
                    ) {
                        if (details.size == 1) {
                            val detail = details.first()
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = detail.value,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = detail.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ink2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (details.size >= 2) {
                            details.forEach { detail ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = detail.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.ink2,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = detail.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (link != null) {
                            CompactCardLink(
                                label = "${link.label} ›",
                                onClick = { onTarget(link.target) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 1×2 窄竖列表流（inner 126~152 × 288dp）：
 * - 头部仅保留图标 + 单行标题（无 serviceLabel/headerLink/chip，避免窄卡标题被压扁）。
 * - 下方依次排布读数 + 紧凑 chip + 1 行副标 + 最多 4 条上下堆叠明细列表（label 在上、value 在下）。
 */
@Composable
private fun Tall1x2Content(
    model: GlanceModel,
    spec: CardSpec,
    accent: Color,
    slots: Set<GlanceSlot>,
    largeFont: Boolean,
    onOpenChipPicker: () -> Unit,
    onTarget: (GlanceTarget) -> Unit
) {
    val palette = CampusTheme.palette
    val isError = model.state == CardState.ERROR
    val action = if (GlanceSlot.ACTION in slots) model.action else null
    val hasAction = action != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(CampusTokens.Space.cardPadding)
    ) {
        // 头部仅图标 + 单行标题
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconGlyph(glyph = spec.iconGlyph, accent = spec.accent, size = 26.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = model.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 读数 + 单位
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            AnimatedReadoutText(
                raw = model.readout,
                color = if (isError) palette.danger else accent,
                fontSize = if (largeFont) 22.sp else 26.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            val unit = compactReadoutUnit(model.readoutUnit)
            if (!unit.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }

        if (GlanceSlot.CHIP in slots && !model.chip.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            GlanceStatusChip(
                model = model,
                accent = spec.accent,
                onOpenChipPicker = onOpenChipPicker
            )
        }

        if (GlanceSlot.SUB in slots && !model.sub.isNullOrBlank()) {
            Text(
                text = model.sub,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) palette.danger else palette.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp)
            )
        }

        if (GlanceSlot.PROGRESS in slots && model.progress != null) {
            Spacer(modifier = Modifier.height(6.dp))
            ProgressBar(progress = model.progress, color = accent)
        }

        if (GlanceSlot.DETAILS in slots) {
            val detailLimit = if (hasAction) {
                minOf(3, GlanceLayoutRules.maxDetails(BentoCardSize.TALL_1X2))
            } else {
                GlanceLayoutRules.maxDetails(BentoCardSize.TALL_1X2)
            }
            val details = model.details.take(detailLimit)
            if (details.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = palette.fill.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    details.forEach { detail ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = detail.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = detail.value,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (action != null) {
            val buttonLabel = model.compactActionLabel ?: action.label
            val showIcon = action.icon == ActionIcon.DROPLET && buttonLabel.length <= 4 && !largeFont
            CompactCardButton(
                label = buttonLabel,
                onClick = { onTarget(action.target) },
                style = action.style,
                loading = action.busy,
                leadingIcon = if (showIcon) WaterDroplet else null,
                rippleLeadingIcon = showIcon && model.state == CardState.RUNNING,
                height = if (largeFont) 44.dp else 36.dp,
                horizontalPadding = 10.dp,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (GlanceSlot.LINK in slots && model.link != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                CompactCardLink(
                    label = "${model.link.label} ›",
                    onClick = { onTarget(model.link.target) }
                )
            }
        }
    }
}

/**
 * 2×2 全宽旗舰仪表盘（inner 288~340 × 284dp）：
 * - 完整头部：图标 + 标题 + switcher ▾ + serviceLabel + headerLink + StatusChip。
 * - 34sp 大字号主读数（大字号 26sp）+ 副说明 + 可选进度条。
 * - 中部浅底结构化面板（`RoundedCornerShape(12.dp)`，`palette.fill.copy(alpha = 0.5f)`）：
 *   有 action 时展示 2 列指标网格（最多 4 项，上 muted label + 下 semibold value）；
 *   无 action 时展示最多 6 行清晰列表（左 muted tag + 右 value Ellipsis）。
 * - 底部整宽 `CampusButton(MD)` 或右对齐文字链。
 */
@Composable
private fun Hero2x2Content(
    model: GlanceModel,
    spec: CardSpec,
    accent: Color,
    slots: Set<GlanceSlot>,
    largeFont: Boolean,
    onOpenSwitcher: () -> Unit,
    onOpenChipPicker: () -> Unit,
    onTarget: (GlanceTarget) -> Unit
) {
    val palette = CampusTheme.palette
    val isError = model.state == CardState.ERROR
    val action = if (GlanceSlot.ACTION in slots) model.action else null
    val hasAction = action != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(CampusTokens.Space.cardPaddingHero)
    ) {
        // 完整头部
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconGlyph(glyph = spec.iconGlyph, accent = spec.accent, size = 28.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (model.switcher != null) {
                            Modifier.clickableNoIndication(onOpenSwitcher)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = model.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (model.switcher != null) {
                        Text(
                            text = "▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.ink3,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
                if (GlanceSlot.SERVICE_LABEL in slots && !model.serviceLabel.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(accent, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = model.serviceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (GlanceSlot.HEADER_LINK in slots) {
                model.headerLink?.let { link ->
                    Spacer(modifier = Modifier.width(6.dp))
                    CompactCardLink(
                        label = link.label,
                        onClick = { onTarget(link.target) }
                    )
                }
            }
            if (GlanceSlot.CHIP in slots && !model.chip.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
                GlanceStatusChip(
                    model = model,
                    accent = spec.accent,
                    onOpenChipPicker = onOpenChipPicker
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 大号主读数行
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            AnimatedReadoutText(
                raw = model.readout,
                color = if (isError) palette.danger else accent,
                fontSize = if (largeFont) 26.sp else 34.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!model.readoutUnit.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = model.readoutUnit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        if (GlanceSlot.SUB in slots && !model.sub.isNullOrBlank()) {
            Text(
                text = model.sub,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) palette.danger else palette.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (GlanceSlot.PROGRESS in slots && model.progress != null) {
            Spacer(modifier = Modifier.height(8.dp))
            ProgressBar(progress = model.progress, color = accent)
        }

        // 中部浅底结构化面板
        if (GlanceSlot.DETAILS in slots) {
            val details = model.details.take(GlanceLayoutRules.maxDetails(BentoCardSize.HERO_2X2))
            if (details.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                if (hasAction) {
                    val gridDetails = details.take(4)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = palette.fill.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        gridDetails.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { detail ->
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = detail.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.ink2,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = detail.value,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = palette.fill.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        details.forEach { detail ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = detail.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ink2,
                                    maxLines = 1
                                )
                                Text(
                                    text = detail.value,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 底部整宽动作按钮或右对齐文字链
        if (action != null) {
            if (action.icon == ActionIcon.DROPLET && model.state == CardState.RUNNING) {
                CompactCardButton(
                    label = action.label,
                    onClick = { onTarget(action.target) },
                    style = action.style,
                    loading = action.busy,
                    leadingIcon = WaterDroplet,
                    rippleLeadingIcon = true,
                    height = if (largeFont) 44.dp else 40.dp,
                    horizontalPadding = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                CampusButton(
                    label = action.label,
                    onClick = { onTarget(action.target) },
                    style = action.style,
                    size = ButtonSize.MD,
                    loading = action.busy,
                    leadingIcon = if (action.icon == ActionIcon.DROPLET) WaterDroplet else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else if (GlanceSlot.LINK in slots && model.link != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                CompactCardLink(
                    label = "${model.link.label} ›",
                    onClick = { onTarget(model.link.target) }
                )
            }
        }
    }
}

private fun compactReadoutUnit(rawUnit: String?): String? =
    rawUnit?.substringBefore(" ·")?.trim()?.takeIf { it.isNotEmpty() }

@Composable
private fun GlanceStatusChip(
    model: GlanceModel,
    accent: PluginAccent,
    onOpenChipPicker: () -> Unit
) {
    val chipText = model.chip ?: return
    val chipClick = if (model.chipPicker != null) {
        Modifier.clickableNoIndication(onOpenChipPicker)
    } else {
        Modifier
    }
    StatusChip(
        text = chipText,
        tone = when (model.state) {
            CardState.RUNNING -> ChipTone.TINT
            CardState.ERROR -> ChipTone.DANGER
            else -> ChipTone.NEUTRAL
        },
        accent = accent,
        modifier = chipClick
    )
}

/** 卡片内紧凑文字链：避免 `CampusTextLink` 的 36dp 最小高撑爆 2×1 单行头部。 */
@Composable
private fun CompactCardLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = CampusTheme.palette
    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clickableNoIndication(onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.water,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 卡片内紧凑按钮：沿用 [CampusButton] 的色彩、圆角与按压反馈，收紧水平内边距防止 1×1 / 2×1 裁字。 */
@Composable
private fun CompactCardButton(
    label: String,
    onClick: () -> Unit,
    style: ActionStyle,
    loading: Boolean,
    leadingIcon: ImageVector?,
    height: Dp,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    rippleLeadingIcon: Boolean = false
) {
    val palette = CampusTheme.palette
    val container = when (style) {
        ActionStyle.DANGER -> palette.danger
        ActionStyle.SECONDARY -> palette.fill
        ActionStyle.PRIMARY -> palette.water
    }
    val contentColor = when (style) {
        ActionStyle.DANGER -> palette.surface
        ActionStyle.SECONDARY -> palette.ink
        ActionStyle.PRIMARY -> palette.surface
    }
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier
            .height(height)
            .pressScale(interaction),
        enabled = !loading,
        interactionSource = interaction,
        shape = CampusTokens.Shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = contentColor,
            disabledContainerColor = palette.fill,
            disabledContentColor = palette.ink3
        ),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 0.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
            } else if (leadingIcon != null) {
                DropletIconWithRipple(
                    icon = leadingIcon,
                    tint = contentColor,
                    ripple = rippleLeadingIcon,
                    iconSize = 14.dp
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 出水中（RUNNING）为水滴图标叠加轻柔双圈脉冲波纹（参数来自 `CampusTokens.Motion.dropletRippleMs`）。 */
@Composable
private fun DropletIconWithRipple(
    icon: ImageVector,
    tint: Color,
    ripple: Boolean,
    iconSize: Dp
) {
    if (!ripple) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
        return
    }
    val transition = rememberInfiniteTransition(label = "dropletRipple")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = CampusTokens.Motion.dropletRippleMs.toInt(),
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "dropletRipplePhase"
    )
    Box(
        modifier = Modifier.size(iconSize + 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxR = size.minDimension * 0.52f
            val r1 = maxR * (0.35f + 0.65f * phase)
            val a1 = (1f - phase) * 0.45f
            drawCircle(
                color = tint.copy(alpha = a1),
                radius = r1,
                style = Stroke(width = 1.2.dp.toPx())
            )
            val p2 = (phase + 0.5f) % 1f
            val r2 = maxR * (0.35f + 0.65f * p2)
            val a2 = (1f - p2) * 0.45f
            drawCircle(
                color = tint.copy(alpha = a2),
                radius = r2,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun ProgressBar(progress: Float, color: Color) {
    val palette = CampusTheme.palette
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glanceProgress"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .background(palette.fill, CircleShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animatedProgress)
                .background(color, CircleShape)
        )
    }
}

/**
 * 「出水中」流光描边（设计 `.card.run::after`）。
 *
 * 组成：一圈静态淡描边（任何时刻都能看出边界）+ 一条沿边框扫过的高光。
 * 高光用**旋转的线性渐变**实现——**只转渐变，不转几何**。
 */
@Composable
private fun Modifier.runningBand(accent: Color, cornerDp: Dp): Modifier {
    val transition = rememberInfiniteTransition(label = "runningBand")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(CampusTokens.Motion.borderBandMs.toInt(), easing = LinearEasing)
        ),
        label = "runningBandPhase"
    )
    return drawWithCache {
        val strokeWidth = 3.dp.toPx()
        val outerStroke = Stroke(width = 9.dp.toPx())
        val innerStroke = Stroke(width = strokeWidth)
        val corner = CornerRadius(cornerDp.toPx())
        val outerGlowColor = accent.copy(alpha = 0.16f)
        val baseRingColor = accent.copy(alpha = 0.30f)
        val gradientColors = listOf(
            accent.copy(alpha = 0f),
            accent.copy(alpha = 0.35f),
            accent,
            accent,
            Color.White,
            accent,
            accent,
            accent.copy(alpha = 0.35f),
            accent.copy(alpha = 0f)
        )
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = hypot(size.width, size.height) / 2f
        val colorInts = gradientColors.map { it.toArgb() }.toIntArray()
        val baseShader = android.graphics.LinearGradient(
            cx - radius,
            cy,
            cx + radius,
            cy,
            colorInts,
            null,
            android.graphics.Shader.TileMode.CLAMP
        )
        val shaderMatrix = android.graphics.Matrix()
        val rotatingBrush = object : ShaderBrush() {
            override fun createShader(size: Size): Shader = baseShader
        }

        onDrawWithContent {
            drawContent()
            drawRoundRect(
                color = outerGlowColor,
                style = outerStroke,
                cornerRadius = corner
            )
            drawRoundRect(
                color = baseRingColor,
                style = innerStroke,
                cornerRadius = corner
            )
            val degrees = Math.toDegrees(phaseState.value.toDouble()).toFloat()
            shaderMatrix.setRotate(degrees, cx, cy)
            baseShader.setLocalMatrix(shaderMatrix)
            drawRoundRect(
                brush = rotatingBrush,
                style = innerStroke,
                cornerRadius = corner
            )
        }
    }
}

@Composable
private fun AnimatedReadoutText(
    raw: String?,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    Text(
        text = animatedReadout(raw),
        color = color,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        lineHeight = (fontSize.value * 1.15f).sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineSmall.copy(
            fontFeatureSettings = "tnum"
        ),
        modifier = modifier
    )
}

/**
 * 主读数变化时滚到新值（[CampusTokens.Motion.readoutMs]）。
 *
 * 只有「一个数字 + 可选单位」才做动画：`—`、`未接入`、带千分位的串一律原样显示。
 * 首次组合直接落在当前值，不播 0 → 3945 的假动画。
 */
@Composable
private fun animatedReadout(raw: String?): String {
    val parsed = remember(raw) { ReadoutFormat.parse(raw) } ?: return raw ?: "—"
    val animated = remember { Animatable(parsed.value) }
    LaunchedEffect(parsed.value) {
        if (animated.value != parsed.value) {
            animated.animateTo(
                targetValue = parsed.value,
                animationSpec = tween(
                    durationMillis = CampusTokens.Motion.readoutMs.toInt(),
                    easing = FastOutSlowInEasing
                )
            )
        }
    }
    return ReadoutFormat.format(parsed, animated.value)
}

@Composable
private fun PreviewBentoFrame(
    size: BentoCardSize,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = CampusTheme.palette
    val shape = if (size == BentoCardSize.HERO_2X2) {
        CampusTokens.Shapes.large
    } else {
        CampusTokens.Shapes.medium
    }
    Card(
        modifier = modifier
            .cardDepth(shape = shape, raised = size == BentoCardSize.HERO_2X2)
            .clipToBounds(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.line.copy(alpha = CampusTokens.Depth.borderAlpha))
    ) {
        content()
    }
}

@Composable
private fun GlanceCardSizeMatrixContent() {
    val unitH = CampusTokens.Card.unitHeight
    val tallH = unitH * 2 + CampusTokens.Space.gridGap

    val waterSpec = CardSpec(
        id = "ilife",
        title = "饮用水",
        iconGlyph = "水",
        accent = PluginAccent.WATER,
        defaultSize = BentoCardSize.EXPANDED_2X1,
        supportedSizes = setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1, BentoCardSize.HERO_2X2),
        live = true
    )
    val showerSpec = CardSpec(
        id = "lexiaotong",
        title = "洗浴热水",
        iconGlyph = "浴",
        accent = PluginAccent.BATH,
        defaultSize = BentoCardSize.COMPACT_1X1,
        supportedSizes = setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1),
        live = true
    )
    val scoreSpec = CardSpec(
        id = "score",
        title = "慧积分任务",
        iconGlyph = "积",
        accent = PluginAccent.SCORE,
        defaultSize = BentoCardSize.EXPANDED_2X1,
        supportedSizes = setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1),
        live = true
    )
    val puSpec = CardSpec(
        id = "pocket_campus",
        title = "PU 学分",
        iconGlyph = "学",
        accent = PluginAccent.CREDIT,
        defaultSize = BentoCardSize.COMPACT_1X1,
        supportedSizes = setOf(BentoCardSize.COMPACT_1X1, BentoCardSize.EXPANDED_2X1)
    )
    val scheduleSpec = CardSpec(
        id = "chaoxing_schedule",
        title = "今日课程",
        iconGlyph = "课",
        accent = PluginAccent.CREDIT,
        defaultSize = BentoCardSize.EXPANDED_2X1
    )

    val waterHeroModel = GlanceModel(
        cardId = "ilife",
        state = CardState.RUNNING,
        title = "2 栋 314 饮水机",
        serviceLabel = "慧生活 798",
        chip = "出水中",
        readout = "1.42",
        readoutUnit = "L",
        sub = "正在稳定出水 · 支付宝免密代扣",
        details = listOf(
            GlanceDetail("实时流速", "2.15 L/min"),
            GlanceDetail("本次费用", "¥0.24"),
            GlanceDetail("当前积分", "1,280 分"),
            GlanceDetail("扣费账号", "138****8888")
        ),
        action = GlanceAction(
            label = "停止出水",
            target = GlanceTarget.Command("water.toggle"),
            style = ActionStyle.DANGER,
            icon = ActionIcon.DROPLET
        ),
        switcher = GlanceSwitcher(
            options = listOf(
                GlanceOption("d1", "2 栋 314 饮水机", true),
                GlanceOption("d2", "图书馆二楼直饮水", false)
            ),
            commandId = "device.switch"
        ),
        compactActionLabel = "停止"
    )

    val scheduleModel = GlanceModel(
        cardId = "chaoxing_schedule",
        state = CardState.IDLE,
        title = "今日课程",
        serviceLabel = "学习通",
        chip = "第 14 周",
        readout = "4",
        readoutUnit = "节 · 今日",
        sub = "下节 14:00 操作系统 · 教三 204",
        details = listOf(
            GlanceDetail("08:00 · 教一 102", "高等数学（上）"),
            GlanceDetail("10:05 · 实训 B301", "计算机网络实验"),
            GlanceDetail("14:00 · 教三 204", "操作系统原理"),
            GlanceDetail("16:00 · 体育馆", "大学体育 · 羽毛球"),
            GlanceDetail("19:00 · 图书馆", "学术论文写作选修"),
            GlanceDetail("明日首节", "08:00 数据结构")
        ),
        link = GlanceAction(label = "完整周课表", target = GlanceTarget.Command("chaoxing.schedule")),
        compactSub = "下节 14:00 操作系统"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pageBackground()
            .padding(CampusTokens.Space.pageMargin),
        verticalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)
    ) {
        // Row 1: 1×1 Action + 1×1 Info
        Row(horizontalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)) {
            PreviewBentoFrame(
                size = BentoCardSize.COMPACT_1X1,
                modifier = Modifier
                    .weight(1f)
                    .height(unitH)
            ) {
                GlanceCard(
                    model = GlanceModel(
                        cardId = "ilife",
                        state = CardState.IDLE,
                        title = "直饮水",
                        serviceLabel = "慧生活 798",
                        chip = "待机",
                        readout = "320",
                        readoutUnit = "ml · 上次",
                        sub = "上次耗时 12.0秒",
                        action = GlanceAction(
                            label = "开始出水",
                            target = GlanceTarget.Command("water.toggle"),
                            icon = ActionIcon.DROPLET
                        ),
                        compactActionLabel = "出水"
                    ),
                    spec = waterSpec,
                    size = BentoCardSize.COMPACT_1X1,
                    onTarget = {}
                )
            }
            PreviewBentoFrame(
                size = BentoCardSize.COMPACT_1X1,
                modifier = Modifier
                    .weight(1f)
                    .height(unitH)
            ) {
                GlanceCard(
                    model = GlanceModel(
                        cardId = "pocket_campus",
                        state = CardState.IDLE,
                        title = "PU 学分",
                        readout = "14.5",
                        readoutUnit = "分",
                        sub = "已参与 18 场活动 · 达标 80%",
                        compactSub = "18 场活动 · 已达标"
                    ),
                    spec = puSpec,
                    size = BentoCardSize.COMPACT_1X1,
                    onTarget = {}
                )
            }
        }

        // Row 2: 1×1 Error + 1×1 Action without readout
        Row(horizontalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)) {
            PreviewBentoFrame(
                size = BentoCardSize.COMPACT_1X1,
                modifier = Modifier
                    .weight(1f)
                    .height(unitH)
            ) {
                GlanceCard(
                    model = GlanceModel(
                        cardId = "lexiaotong",
                        state = CardState.ERROR,
                        title = "洗浴热水",
                        chip = "云端离线",
                        readout = "—",
                        action = GlanceAction(
                            label = "开始热水",
                            target = GlanceTarget.Command("shower.toggle"),
                            icon = ActionIcon.DROPLET
                        )
                    ),
                    spec = showerSpec,
                    size = BentoCardSize.COMPACT_1X1,
                    onTarget = {}
                )
            }
            PreviewBentoFrame(
                size = BentoCardSize.COMPACT_1X1,
                modifier = Modifier
                    .weight(1f)
                    .height(unitH)
            ) {
                GlanceCard(
                    model = GlanceModel(
                        cardId = "score",
                        state = CardState.IDLE,
                        title = "慧积分",
                        readout = "860",
                        readoutUnit = "分 · 可抵 8.6 元",
                        action = GlanceAction(
                            label = "去领取",
                            target = GlanceTarget.Command("score.run")
                        )
                    ),
                    spec = scoreSpec,
                    size = BentoCardSize.COMPACT_1X1,
                    onTarget = {}
                )
            }
        }

        // Row 3: 2×1 Action Split
        PreviewBentoFrame(
            size = BentoCardSize.EXPANDED_2X1,
            modifier = Modifier
                .fillMaxWidth()
                .height(unitH)
        ) {
            GlanceCard(
                model = GlanceModel(
                    cardId = "lexiaotong",
                    state = CardState.IDLE,
                    title = "洗浴热水",
                    serviceLabel = "乐校通",
                    chip = "云端就绪",
                    readout = "就绪",
                    sub = "蓝牙与云端双通道可用",
                    headerLink = GlanceAction("扫码开阀", GlanceTarget.Command("shower.scan")),
                    action = GlanceAction(
                        label = "开始热水",
                        target = GlanceTarget.Command("shower.toggle"),
                        icon = ActionIcon.DROPLET
                    )
                ),
                spec = showerSpec,
                size = BentoCardSize.EXPANDED_2X1,
                onTarget = {}
            )
        }

        // Row 4: 2×1 Info Split
        PreviewBentoFrame(
            size = BentoCardSize.EXPANDED_2X1,
            modifier = Modifier
                .fillMaxWidth()
                .height(unitH)
        ) {
            GlanceCard(
                model = scheduleModel,
                spec = scheduleSpec,
                size = BentoCardSize.EXPANDED_2X1,
                onTarget = {}
            )
        }

        // Row 5: 1×2 Tall List + 2 stacked 1×1 placeholders beside it
        Row(horizontalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)) {
            PreviewBentoFrame(
                size = BentoCardSize.TALL_1X2,
                modifier = Modifier
                    .weight(1f)
                    .height(tallH)
            ) {
                GlanceCard(
                    model = scheduleModel,
                    spec = scheduleSpec,
                    size = BentoCardSize.TALL_1X2,
                    onTarget = {}
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)
            ) {
                PreviewBentoFrame(
                    size = BentoCardSize.COMPACT_1X1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(unitH)
                ) {
                    GlanceCard(
                        model = GlanceModel(
                            cardId = "score",
                            state = CardState.DONE,
                            title = "慧积分",
                            chip = "今日已领完",
                            readout = "+35",
                            readoutUnit = "分 · 今日",
                            compactSub = "今日已领完 · 08:10"
                        ),
                        spec = scoreSpec,
                        size = BentoCardSize.COMPACT_1X1,
                        onTarget = {}
                    )
                }
                PreviewBentoFrame(
                    size = BentoCardSize.COMPACT_1X1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(unitH)
                ) {
                    GlanceCard(
                        model = GlanceModel(
                            cardId = "lexiaotong",
                            state = CardState.IDLE,
                            title = "洗浴热水",
                            readout = "—",
                            compactSub = "云端就绪 · 一键开阀",
                            action = GlanceAction(
                                label = "开始热水",
                                target = GlanceTarget.Command("shower.toggle"),
                                icon = ActionIcon.DROPLET
                            )
                        ),
                        spec = showerSpec,
                        size = BentoCardSize.COMPACT_1X1,
                        onTarget = {}
                    )
                }
            }
        }

        // Row 6: 2×2 Hero Water Dashboard
        PreviewBentoFrame(
            size = BentoCardSize.HERO_2X2,
            modifier = Modifier
                .fillMaxWidth()
                .height(tallH)
        ) {
            GlanceCard(
                model = waterHeroModel,
                spec = waterSpec,
                size = BentoCardSize.HERO_2X2,
                onTarget = {}
            )
        }

        // Row 7: 2×2 Hero Schedule List
        PreviewBentoFrame(
            size = BentoCardSize.HERO_2X2,
            modifier = Modifier
                .fillMaxWidth()
                .height(tallH)
        ) {
            GlanceCard(
                model = scheduleModel,
                spec = scheduleSpec,
                size = BentoCardSize.HERO_2X2,
                onTarget = {}
            )
        }
    }
}

@Preview(name = "Bento Size Matrix (Light)", showBackground = true, widthDp = 360, heightDp = 1740)
@Composable
private fun GlanceCardSizeMatrixLightPreview() {
    CampusHubTheme(darkTheme = false) {
        GlanceCardSizeMatrixContent()
    }
}

@Preview(
    name = "Bento Size Matrix (Dark)",
    showBackground = true,
    widthDp = 360,
    heightDp = 1740,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun GlanceCardSizeMatrixDarkPreview() {
    CampusHubTheme(darkTheme = true) {
        GlanceCardSizeMatrixContent()
    }
}

@Preview(name = "Bento LargeFont Matrix", showBackground = true, widthDp = 360, heightDp = 760, fontScale = 1.35f)
@Composable
private fun GlanceCardLargeFontPreview() {
    CampusHubTheme(darkTheme = false) {
        CompositionLocalProvider(LocalLargeFont provides true) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pageBackground()
                    .padding(CampusTokens.Space.pageMargin),
                verticalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(CampusTokens.Space.gridGap)) {
                    PreviewBentoFrame(
                        size = BentoCardSize.COMPACT_1X1,
                        modifier = Modifier
                            .weight(1f)
                            .height(168.dp)
                    ) {
                        GlanceCard(
                            model = GlanceModel(
                                cardId = "score",
                                state = CardState.IDLE,
                                title = "积分余额",
                                serviceLabel = "慧生活 798",
                                readout = "860",
                                sub = "大字号应隐藏此副说明",
                                action = GlanceAction(
                                    label = "去领取",
                                    target = GlanceTarget.Command("score.run"),
                                    style = ActionStyle.PRIMARY
                                )
                            ),
                            spec = CardSpec(
                                id = "score",
                                title = "积分余额",
                                iconGlyph = "分",
                                accent = PluginAccent.SCORE,
                                defaultSize = BentoCardSize.COMPACT_1X1,
                                live = true
                            ),
                            size = BentoCardSize.COMPACT_1X1,
                            onTarget = {}
                        )
                    }
                    PreviewBentoFrame(
                        size = BentoCardSize.COMPACT_1X1,
                        modifier = Modifier
                            .weight(1f)
                            .height(168.dp)
                    ) {
                        GlanceCard(
                            model = GlanceModel(
                                cardId = "lexiaotong",
                                state = CardState.ERROR,
                                title = "洗浴热水",
                                chip = "连接异常",
                                readout = "—",
                                action = GlanceAction(
                                    label = "重试",
                                    target = GlanceTarget.Command("shower.toggle")
                                )
                            ),
                            spec = CardSpec(
                                id = "lexiaotong",
                                title = "洗浴热水",
                                iconGlyph = "浴",
                                accent = PluginAccent.BATH,
                                defaultSize = BentoCardSize.COMPACT_1X1,
                                live = true
                            ),
                            size = BentoCardSize.COMPACT_1X1,
                            onTarget = {}
                        )
                    }
                }
                PreviewBentoFrame(
                    size = BentoCardSize.EXPANDED_2X1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                ) {
                    GlanceCard(
                        model = GlanceModel(
                            cardId = "shower",
                            state = CardState.IDLE,
                            title = "洗浴热水",
                            serviceLabel = "乐校通",
                            chip = "云端就绪",
                            readout = "0.00",
                            readoutUnit = "L",
                            sub = "大字号应隐藏此副说明",
                            action = GlanceAction(
                                label = "开始热水",
                                target = GlanceTarget.Command("shower.toggle"),
                                style = ActionStyle.PRIMARY
                            )
                        ),
                        spec = CardSpec(
                            id = "shower",
                            title = "洗浴热水",
                            iconGlyph = "浴",
                            accent = PluginAccent.BATH,
                            defaultSize = BentoCardSize.EXPANDED_2X1,
                            live = true
                        ),
                        size = BentoCardSize.EXPANDED_2X1,
                        onTarget = {}
                    )
                }
                PreviewBentoFrame(
                    size = BentoCardSize.HERO_2X2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    GlanceCard(
                        model = GlanceModel(
                            cardId = "ilife",
                            state = CardState.RUNNING,
                            title = "直饮水",
                            serviceLabel = "慧生活 798",
                            chip = "出水中",
                            readout = "1.42",
                            readoutUnit = "L",
                            sub = "大字号应隐藏此副说明",
                            details = listOf(
                                GlanceDetail("流速", "2.1 L/m"),
                                GlanceDetail("费用", "¥0.24")
                            ),
                            action = GlanceAction(
                                label = "停止出水",
                                target = GlanceTarget.Command("water.toggle"),
                                style = ActionStyle.DANGER,
                                icon = ActionIcon.DROPLET
                            )
                        ),
                        spec = CardSpec(
                            id = "ilife",
                            title = "直饮水",
                            iconGlyph = "水",
                            accent = PluginAccent.WATER,
                            defaultSize = BentoCardSize.HERO_2X2,
                            live = true
                        ),
                        size = BentoCardSize.HERO_2X2,
                        onTarget = {}
                    )
                }
            }
        }
    }
}
