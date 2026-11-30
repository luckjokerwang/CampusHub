package com.campushub.app.core.service

import com.campushub.app.core.model.PluginCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 校园服务注册表。
 *
 * 进程内单例，由 [com.campushub.app.CampusApplication] 在启动时注册内置服务，
 * 并由动态插件管理器增删已安装扩展。所有读方法均基于不可变快照，并发安全。
 */
object ServiceRegistry {

    private val byId = LinkedHashMap<String, CampusService>()
    private val _services = MutableStateFlow<Map<String, CampusService>>(emptyMap())

    /** 当前已注册服务的只读不可变快照流（按注册顺序保序）。 */
    val servicesFlow: StateFlow<Map<String, CampusService>> = _services.asStateFlow()

    @Volatile
    private var activeWaterService: WaterControlService? = null

    @Synchronized
    fun register(service: CampusService) {
        byId[service.id] = service
        if (service is WaterControlService && activeWaterService == null) {
            activeWaterService = service
        }
        _services.value = LinkedHashMap(byId)
    }

    @Synchronized
    fun registerAll(vararg services: CampusService) {
        services.forEach { service ->
            byId[service.id] = service
            if (service is WaterControlService && activeWaterService == null) {
                activeWaterService = service
            }
        }
        _services.value = LinkedHashMap(byId)
    }

    /** 当前激活的水控服务；未注册任何水控服务时为 null。 */
    fun water(): WaterControlService? = activeWaterService

    /** 手动切换激活的水控服务（未来同时安装多个水控服务时使用）。 */
    @Synchronized
    fun activateWater(id: String) {
        val service = byId[id]
        if (service is WaterControlService) activeWaterService = service
    }

    fun byCategory(category: PluginCategory): List<CampusService> =
        _services.value.values.filter { it.category == category }

    fun all(): List<CampusService> = _services.value.values.toList()

    /** 按 id 取服务；未注册时为 null。 */
    fun get(id: String): CampusService? = _services.value[id]

    /** 注销指定服务；若被注销的是当前激活的水控服务，自动回退到剩余首个水控服务。 */
    @Synchronized
    fun unregister(id: String): CampusService? {
        val removed = byId.remove(id) ?: return null
        if (activeWaterService?.id == id) {
            activeWaterService = byId.values.filterIsInstance<WaterControlService>().firstOrNull()
        }
        _services.value = LinkedHashMap(byId)
        return removed
    }

    @Synchronized
    fun clear() {
        byId.clear()
        activeWaterService = null
        _services.value = emptyMap()
    }
}
