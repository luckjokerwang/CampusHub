package com.campushub.app.core.plugin

/**
 * 插件声明（manifest）。
 *
 * 插件只提供数据：卡片要看什么（[CardSpec]）、详情页分几段（`DetailPage`）、
 * 登录/配置表单长什么样（`ConfigGroup`）。**插件不得自带 Compose UI**，
 * 也不得新增标签页或页面——宿主统一渲染，新增插件不增加屏幕数。
 *
 * 数值与视觉约束见 `design/tokens.json` 与 `docs/specs/plugin-contract.md`。
 */

/** 强调色角色。同屏最多 4 个；未接入项一律用 [NEUTRAL]（ink3）。 */
enum class PluginAccent { WATER, BATH, CREDIT, SCORE, NEUTRAL }

/**
 * 插件来源。
 *
 * - [BUILTIN]：随主安装包内置的核心服务，不可卸载；
 * - [OFFICIAL]：官方签名插件源分发的声明式/扩展插件；
 * - [USER]：仅 Debug 构建开放的本地导入调试包。
 */
enum class PluginSource { BUILTIN, OFFICIAL, USER }

/**
 * 一张卡片的声明。
 *
 * @param id 卡片 id，同时是布局持久化与 glance 查表的键。沿用旧 id 以便旧布局迁移。
 * @param title 卡片标题（不用服务名，服务名放 `GlanceModel.serviceLabel`）。
 * @param iconGlyph 单字图标字形（如「水」「浴」「学」）。
 * @param live true = 该卡由宿主会话/积分状态机产出（只允许水控与积分任务），
 *             插件不必实现 `GlanceSource`；false = 插件自己实现 `GlanceSource`。
 */
data class CardSpec(
    val id: String,
    val title: String,
    val iconGlyph: String,
    val accent: PluginAccent,
    val defaultSize: BentoCardSize,
    val supportedSizes: Set<BentoCardSize> = BentoCardSize.entries.toSet(),
    val defaultVisible: Boolean = true,
    val live: Boolean = false
) {
    init {
        require(supportedSizes.isNotEmpty()) {
            "CardSpec($id) supportedSizes must not be empty"
        }
        require(defaultSize in supportedSizes) {
            "CardSpec($id) defaultSize=$defaultSize must be in supportedSizes=$supportedSizes"
        }
    }

    /** 是否支持占满整行（2 列），用于首页首位卡判定与拖拽校验。 */
    val supportsFullWidth: Boolean
        get() = supportedSizes.any { it.colSpan == 2 }

    /** 将任意持久化或目标尺寸平滑夹紧到本卡片的 [supportedSizes] 内。 */
    fun clampSize(size: BentoCardSize): BentoCardSize {
        if (size in supportedSizes) return size
        val fallbackOrder = when (size) {
            BentoCardSize.HERO_2X2 -> listOf(
                BentoCardSize.EXPANDED_2X1,
                BentoCardSize.TALL_1X2,
                BentoCardSize.COMPACT_1X1
            )
            BentoCardSize.TALL_1X2 -> listOf(
                BentoCardSize.COMPACT_1X1,
                BentoCardSize.EXPANDED_2X1,
                BentoCardSize.HERO_2X2
            )
            BentoCardSize.EXPANDED_2X1 -> listOf(
                BentoCardSize.COMPACT_1X1,
                BentoCardSize.HERO_2X2,
                BentoCardSize.TALL_1X2
            )
            BentoCardSize.COMPACT_1X1 -> listOf(
                BentoCardSize.EXPANDED_2X1,
                BentoCardSize.TALL_1X2,
                BentoCardSize.HERO_2X2
            )
        }
        return fallbackOrder.firstOrNull { it in supportedSizes } ?: defaultSize
    }
}

/**
 * 一个服务的完整声明。
 *
 * @param id 与服务 `CampusService.id` 相同，也是 `SecureStorage.forPlugin(id)` 的命名空间。
 * @param version 展示用版本号（如 `v3.1.9`），无版本概念时为 null。
 * @param author 提供方/作者名称。
 * @param allowedHosts 该服务通信的官方域名白名单（强制 HTTPS 直连）。
 * @param permissions 所需系统与设备能力说明。
 * @param capabilities 向宿主声明提供的核心能力列表。
 */
data class PluginManifest(
    val id: String,
    val name: String,
    val description: String,
    val iconGlyph: String,
    val accent: PluginAccent,
    val version: String? = null,
    val source: PluginSource = PluginSource.BUILTIN,
    val cards: List<CardSpec>,
    val author: String = "CampusHub",
    val allowedHosts: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val capabilities: List<String> = emptyList()
)
