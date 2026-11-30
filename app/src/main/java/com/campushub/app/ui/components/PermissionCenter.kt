package com.campushub.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.campushub.app.core.permission.CampusPermission
import com.campushub.app.core.permission.PermissionAction
import com.campushub.app.core.permission.PermissionGate
import com.campushub.app.core.plugin.ActionStyle
import com.campushub.app.ui.theme.CampusHubTheme
import com.campushub.app.ui.theme.CampusTheme

/**
 * 统一权限引导（所有业务复用，行为对齐主流 App）：
 *
 * 1. 先讲清楚「为什么需要」；
 * 2. 逐项显示实时授权状态（绿勾 / 红叉）；
 * 3. 能弹系统框的先弹系统框，被永久拒绝或属于特殊权限的直接跳系统设置并把按钮文案换成「去设置开启」；
 * 4. 从系统设置返回（`ON_RESUME`）自动重检，全部满足后可自动续跑原操作。
 *
 * 本文件属于公开壳通用闭包：只允许依赖 Android SDK / AndroidX 与通用核心包，禁止引入私有业务包。
 */
@Composable
fun PermissionGuideDialog(
    title: String,
    rationale: String,
    permissions: List<CampusPermission>,
    customReasons: Map<CampusPermission, String> = emptyMap(),
    includeRomBackgroundTip: Boolean = false,
    feedback: String? = null,
    confirmLabel: String = "完成",
    dismissLabel: String = "暂不开启",
    onDismiss: () -> Unit,
    onConfirm: (() -> Unit)? = null,
    onAllGranted: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val palette = CampusTheme.palette

    var granted by remember(permissions) { mutableStateOf(readGranted(context, permissions)) }
    val permanentlyDenied = remember { mutableStateMapOf<CampusPermission, Boolean>() }
    var pending by remember { mutableStateOf<CampusPermission?>(null) }

    fun refresh() {
        granted = readGranted(context, permissions)
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val requested = pending
        pending = null
        refresh()
        if (requested != null) {
            permanentlyDenied[requested] = isPermanentlyDenied(context, requested)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    val allGranted = granted.values.all { it }
    LaunchedEffect(allGranted) {
        if (allGranted) onAllGranted?.invoke()
    }

    fun onAction(permission: CampusPermission) {
        val runtime = PermissionGate.runtimePermissionsFor(permission)
        val action = PermissionGate.resolveAction(
            hasRuntimeDialog = runtime.isNotEmpty(),
            permanentlyDenied = permanentlyDenied[permission] == true
        )
        if (action == PermissionAction.SYSTEM_DIALOG) {
            pending = permission
            launcher.launch(runtime.toTypedArray())
        } else {
            PermissionGate.openSystemSettingsFor(context, permission)
        }
    }

    val items = permissions.map { permission ->
        val runtime = PermissionGate.runtimePermissionsFor(permission)
        val action = PermissionGate.resolveAction(
            hasRuntimeDialog = runtime.isNotEmpty(),
            permanentlyDenied = permanentlyDenied[permission] == true
        )
        PermissionItemState(
            permission = permission,
            granted = granted[permission] == true,
            actionLabel = if (action == PermissionAction.SYSTEM_DIALOG) permission.grantLabel else "去设置开启",
            description = customReasons[permission] ?: permission.defaultReason
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.ink
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                PermissionGuideBody(
                    rationale = rationale,
                    items = items,
                    includeRomBackgroundTip = includeRomBackgroundTip,
                    feedback = feedback,
                    onAction = ::onAction,
                    onOpenAppSettings = { PermissionGate.openAppDetailsSettings(context) }
                )
            }
        },
        confirmButton = {
            CampusButton(
                label = confirmLabel,
                onClick = { if (onConfirm != null) onConfirm() else onDismiss() },
                style = ActionStyle.PRIMARY,
                size = ButtonSize.SM
            )
        },
        dismissButton = {
            CampusButton(
                label = dismissLabel,
                onClick = onDismiss,
                style = ActionStyle.SECONDARY,
                size = ButtonSize.SM
            )
        }
    )
}

/** 单项权限在弹窗里的展示状态。 */
data class PermissionItemState(
    val permission: CampusPermission,
    val granted: Boolean,
    val actionLabel: String,
    val description: String = permission.defaultReason
)

/** 弹窗正文：纯展示，便于 `@Preview` 离线出图。 */
@Composable
fun PermissionGuideBody(
    rationale: String,
    items: List<PermissionItemState>,
    includeRomBackgroundTip: Boolean,
    feedback: String?,
    onAction: (CampusPermission) -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = CampusTheme.palette
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = rationale,
            style = MaterialTheme.typography.bodySmall,
            color = palette.ink2
        )
        items.forEachIndexed { index, item ->
            PermissionItemCard(
                title = "${index + 1}. ${item.permission.title}",
                isGranted = item.granted,
                description = item.description,
                actionLabel = item.actionLabel,
                onAction = { onAction(item.permission) }
            )
        }
        if (includeRomBackgroundTip) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceAlt, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "后台高耗电与自启动（重要）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink
                )
                Text(
                    text = "vivo / iQOO / OriginOS、小米、OPPO、华为等机型：请在系统设置中为本应用开启「自启动」" +
                        "「允许后台高耗电」「后台弹出界面」，并在多任务界面锁定后台卡片，否则锁屏后可能被系统强杀，闹钟不响。",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.ink3
                )
                CampusButton(
                    label = "打开应用系统设置",
                    onClick = onOpenAppSettings,
                    style = ActionStyle.SECONDARY,
                    size = ButtonSize.SM,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (!feedback.isNullOrBlank()) {
            Text(
                text = feedback,
                style = MaterialTheme.typography.labelSmall,
                color = palette.danger,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun PermissionItemCard(
    title: String,
    isGranted: Boolean,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = CampusTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceAlt, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .background(if (isGranted) palette.water else palette.danger, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isGranted) Icons.Default.Check else Icons.Default.Close,
                        contentDescription = null,
                        tint = palette.surface,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isGranted) "已授权" else "未授权",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGranted) palette.water else palette.danger,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Text(
            text = description,
            style = MaterialTheme.typography.labelSmall,
            color = palette.ink3
        )
        if (!isGranted) {
            CampusButton(
                label = actionLabel,
                onClick = onAction,
                style = ActionStyle.SECONDARY,
                size = ButtonSize.SM,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** 一次待处理的权限请求（缺失时才会弹窗）。 */
internal class PendingPermissionRequest(
    val title: String,
    val rationale: String,
    val permissions: List<CampusPermission>,
    val onGranted: () -> Unit
)

/**
 * 点击触发场景的轻量入口（扫码、蓝牙开阀、蓝牙扫描等）：
 * 权限已齐则零打扰直接执行；缺失才弹 [PermissionGuideDialog]，授权完成自动续跑。
 */
@Stable
class PermissionRequester internal constructor(
    private val context: Context,
    private val pending: MutableState<PendingPermissionRequest?>
) {
    fun request(
        title: String,
        rationale: String,
        permissions: List<CampusPermission>,
        onGranted: () -> Unit
    ) {
        if (permissions.all { PermissionGate.isGranted(context, it) }) {
            onGranted()
            return
        }
        pending.value = PendingPermissionRequest(title, rationale, permissions, onGranted)
    }
}

/** 创建 [PermissionRequester]；缺权限时它会在当前位置挂出统一引导弹窗。 */
@Composable
fun rememberPermissionRequester(): PermissionRequester {
    val context = LocalContext.current
    val pending = remember { mutableStateOf<PendingPermissionRequest?>(null) }
    val requester = remember(context) { PermissionRequester(context, pending) }
    val request = pending.value
    if (request != null) {
        PermissionGuideDialog(
            title = request.title,
            rationale = request.rationale,
            permissions = request.permissions,
            onDismiss = { pending.value = null },
            onConfirm = { pending.value = null },
            onAllGranted = {
                pending.value = null
                request.onGranted()
            }
        )
    }
    return requester
}

private fun readGranted(context: Context, permissions: List<CampusPermission>): Map<CampusPermission, Boolean> =
    permissions.associateWith { PermissionGate.isGranted(context, it) }

/** 已申请过仍未授予，且系统不再解释理由 → 视为被永久拒绝，只能跳设置页。 */
private fun isPermanentlyDenied(context: Context, permission: CampusPermission): Boolean {
    if (PermissionGate.isGranted(context, permission)) return false
    val activity = context.findActivity() ?: return false
    val runtime = PermissionGate.runtimePermissionsFor(permission)
    return runtime.any {
        ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val previewItems = listOf(
    PermissionItemState(CampusPermission.NOTIFICATIONS, granted = true, actionLabel = "开启通知"),
    PermissionItemState(CampusPermission.EXACT_ALARM, granted = false, actionLabel = "去授权"),
    PermissionItemState(CampusPermission.FULL_SCREEN_INTENT, granted = false, actionLabel = "去设置开启")
)

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun PermissionGuideBodyLightPreview() {
    CampusHubTheme(darkTheme = false) {
        Box(modifier = Modifier.background(CampusTheme.palette.surface).padding(16.dp)) {
            PermissionGuideBody(
                rationale = "课程闹钟需要以下权限，才能在熄屏或后台时准点响铃：",
                items = previewItems,
                includeRomBackgroundTip = true,
                feedback = "还有 2 项未开启，闹钟可能不会准点响起",
                onAction = {},
                onOpenAppSettings = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun PermissionGuideBodyDarkPreview() {
    CampusHubTheme(darkTheme = true) {
        Box(modifier = Modifier.background(CampusTheme.palette.surface).padding(16.dp)) {
            PermissionGuideBody(
                rationale = "课程闹钟需要以下权限，才能在熄屏或后台时准点响铃：",
                items = previewItems,
                includeRomBackgroundTip = true,
                feedback = null,
                onAction = {},
                onOpenAppSettings = {}
            )
        }
    }
}
