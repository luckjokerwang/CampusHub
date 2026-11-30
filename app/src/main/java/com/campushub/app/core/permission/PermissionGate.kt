package com.campushub.app.core.permission

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 应用涉及的全部系统权限/能力。UI 层（[com.campushub.app.ui.components.PermissionGuideDialog]）
 * 与业务层都以这个枚举为准，避免每个页面各写一套申请逻辑。
 *
 * @param title 面向用户的名称。
 * @param defaultReason 默认的「为什么需要」说明，场景不额外说明时直接展示。
 * @param grantLabel 未授权时卡片上的主操作文案。
 */
enum class CampusPermission(
    val title: String,
    val defaultReason: String,
    val grantLabel: String
) {
    NOTIFICATIONS(
        title = "通知权限",
        defaultReason = "用于发送上课提醒、低电预警与任务进度通知",
        grantLabel = "开启通知"
    ),
    EXACT_ALARM(
        title = "精确闹钟",
        defaultReason = "保证课程闹钟与定时任务准点触发，不被系统延后",
        grantLabel = "去授权"
    ),
    BATTERY_OPTIMIZATION(
        title = "电池优化白名单",
        defaultReason = "防止息屏后进程被系统冻结，导致后台闹钟与定时任务不响",
        grantLabel = "加入白名单"
    ),
    FULL_SCREEN_INTENT(
        title = "锁屏全屏响铃",
        defaultReason = "Android 14+ 需手动开启，用于熄屏/后台时自动拉起全屏响铃页",
        grantLabel = "去开启"
    ),
    CAMERA(
        title = "相机权限",
        defaultReason = "用于扫描水机设备码与学习通课堂签到二维码",
        grantLabel = "开启相机"
    ),
    BLUETOOTH(
        title = "附近蓝牙设备",
        defaultReason = "用于扫描并连接乐校通蓝牙水表",
        grantLabel = "开启蓝牙权限"
    ),
    INSTALL_PACKAGES(
        title = "安装应用更新",
        defaultReason = "应用内下载新版后需允许唤起系统安装器",
        grantLabel = "允许安装"
    )
}

/** 点击某项权限卡片后应走的路径。 */
enum class PermissionAction {
    /** 弹系统运行时权限对话框。 */
    SYSTEM_DIALOG,

    /** 无法再弹系统框（特殊权限或已被永久拒绝），直接跳系统设置页。 */
    OPEN_SETTINGS
}

/**
 * 系统权限/能力的单一事实源。
 *
 * 精确闹钟、电池优化白名单、通知权限、全屏意图、相机、蓝牙、安装来源等检查此前散落在
 * 各调度器、ViewModel、弹窗与设置页中，逻辑重复且容易漂移（课程提醒曾遗漏电池优化检查，
 * 导致进程冻结后闹钟不投递）。所有「能不能定时/能不能提醒/能不能扫码」的判定统一收到这里；
 * 上层旧方法保留为薄封装委托，避免一次性改动全部调用方。
 *
 * 本文件属于公开壳通用闭包：只允许依赖 Android SDK / AndroidX，禁止引入私有业务包。
 */
object PermissionGate {

    const val TAG = "PermissionGate"

    /** 精确闹钟权限（Android 12+ 需用户授权，targetSdk 33+ 默认拒绝）。 */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return true
        return alarmManager.canScheduleExactAlarms()
    }

    /**
     * 是否加入电池优化白名单。
     *
     * 这是定时/提醒能否准点的前提：未豁免时进程被 cached-app freezer 冻结，
     * AlarmManager 到点也不投递（dumpsys alarm 记为 Reason=frozen）。
     */
    fun isBatteryOptimizationExempt(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val power = context.getSystemService(PowerManager::class.java) ?: return true
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** 通知权限：Android 13+ 运行时权限 + 系统通知总开关。 */
    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * 能否用全屏意图拉起锁屏响铃页。
     *
     * Android 14（API 34）起，非通话/闹钟类默认应用的 `USE_FULL_SCREEN_INTENT` 默认关闭，
     * 必须用户在系统设置里手动开启；否则 `setFullScreenIntent` 会被静默降级成普通通知，
     * 熄屏/后台时响铃页绝不会自动弹出。
     */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return true
        return manager.canUseFullScreenIntent()
    }

    /** 是否允许本应用安装 APK（应用内更新用）。 */
    fun canInstallPackages(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return context.packageManager.canRequestPackageInstalls()
    }

    /** 蓝牙所需运行时权限：API 31+ 为「附近设备」，旧版扫描依赖定位权限。 */
    fun bluetoothRuntimePermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdkInt >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    /** 某项权限对应的运行时权限清单；特殊权限（精确闹钟/白名单/全屏/安装）返回空列表。 */
    fun runtimePermissionsFor(
        permission: CampusPermission,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): List<String> = when (permission) {
        CampusPermission.NOTIFICATIONS ->
            if (sdkInt >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        CampusPermission.CAMERA -> listOf(Manifest.permission.CAMERA)
        CampusPermission.BLUETOOTH -> bluetoothRuntimePermissions(sdkInt)
        CampusPermission.EXACT_ALARM,
        CampusPermission.BATTERY_OPTIMIZATION,
        CampusPermission.FULL_SCREEN_INTENT,
        CampusPermission.INSTALL_PACKAGES -> emptyList()
    }

    /** 纯决策：有运行时对话框且未被永久拒绝才弹系统框，其余一律跳系统设置。 */
    fun resolveAction(hasRuntimeDialog: Boolean, permanentlyDenied: Boolean): PermissionAction =
        if (hasRuntimeDialog && !permanentlyDenied) PermissionAction.SYSTEM_DIALOG else PermissionAction.OPEN_SETTINGS

    /** 某项权限当前是否已满足。 */
    fun isGranted(context: Context, permission: CampusPermission): Boolean = when (permission) {
        CampusPermission.NOTIFICATIONS -> canPostNotifications(context)
        CampusPermission.EXACT_ALARM -> canScheduleExactAlarms(context)
        CampusPermission.BATTERY_OPTIMIZATION -> isBatteryOptimizationExempt(context)
        CampusPermission.FULL_SCREEN_INTENT -> canUseFullScreenIntent(context)
        CampusPermission.INSTALL_PACKAGES -> canInstallPackages(context)
        CampusPermission.CAMERA,
        CampusPermission.BLUETOOTH -> runtimePermissionsFor(permission).all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /** 跳到该权限最直接的系统设置入口。 */
    fun openSystemSettingsFor(context: Context, permission: CampusPermission) {
        when (permission) {
            CampusPermission.NOTIFICATIONS -> openNotificationSettings(context)
            CampusPermission.EXACT_ALARM -> requestExactAlarmAccess(context)
            CampusPermission.BATTERY_OPTIMIZATION -> requestBatteryOptimizationExempt(context)
            CampusPermission.FULL_SCREEN_INTENT -> requestFullScreenIntentAccess(context)
            CampusPermission.INSTALL_PACKAGES -> openInstallPackagesSettings(context)
            CampusPermission.CAMERA,
            CampusPermission.BLUETOOTH -> openAppDetailsSettings(context)
        }
    }

    /** 请求精确闹钟授权；已授权或 ROM 不支持该入口时静默返回。 */
    fun requestExactAlarmAccess(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (alarmManager.canScheduleExactAlarms()) return
        try {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Exact alarm settings page unavailable on this ROM", e)
            openAppDetailsSettings(context)
        }
    }

    /** 弹系统「忽略电池优化」对话框；失败时退回列表页。 */
    fun requestBatteryOptimizationExempt(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        if (isBatteryOptimizationExempt(context)) return
        val packageUri = Uri.parse("package:${context.packageName}")
        try {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Battery optimization dialog unavailable, open list instead", e)
            try {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (inner: Exception) {
                Log.w(TAG, "Battery optimization settings unavailable on this ROM", inner)
            }
        }
    }

    /** 跳全屏意图授权页（Android 14+）；低版本或 ROM 不支持时回退应用详情页。 */
    fun requestFullScreenIntentAccess(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            openAppDetailsSettings(context)
            return
        }
        if (canUseFullScreenIntent(context)) return
        try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Full screen intent settings unavailable on this ROM", e)
            openAppDetailsSettings(context)
        }
    }

    /** 跳「安装未知应用」授权页；失败回退应用详情页。 */
    fun openInstallPackagesSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unknown app sources settings unavailable", e)
            openAppDetailsSettings(context)
        }
    }

    /** 打开通知设置页（通知权限被永久拒绝时引导用户手动开启）。 */
    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Notification settings unavailable", e)
        }
    }

    /** 打开应用详情设置页，供用户手动配置自启动/高耗电等 ROM 专属开关。 */
    fun openAppDetailsSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open application details settings", e)
        }
    }

    /** 定时类能力（自动积分 / 课程提醒）所需的必要权限是否全部满足。 */
    fun hasAllSchedulingPermissions(context: Context): Boolean =
        canScheduleExactAlarms(context) && isBatteryOptimizationExempt(context)

    /**
     * 课程提醒缺失的能力清单，用于设置页逐项提示。
     * 通知权限只对通知模式必需；闹钟模式额外要求全屏意图可用（Android 14+）。
     */
    fun missingForReminders(
        context: Context,
        needsNotification: Boolean,
        isAlarmMode: Boolean = false
    ): List<String> {
        val missing = mutableListOf<String>()
        if (!isBatteryOptimizationExempt(context)) missing += "电池优化白名单"
        if (!canScheduleExactAlarms(context)) missing += "精确闹钟"
        if (needsNotification && !canPostNotifications(context)) missing += "通知权限"
        if (isAlarmMode && !canUseFullScreenIntent(context)) missing += "锁屏全屏响铃"
        return missing
    }
}
