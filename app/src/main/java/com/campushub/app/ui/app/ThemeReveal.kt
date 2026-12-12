package com.campushub.app.ui.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.hypot
import kotlin.math.max
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 主题切换时的「水滴扩散」过渡。
 *
 * 做法与系统深色模式切换一致：切换前先把当前界面抓成一张快照，切换后把快照盖在新主题之上，
 * 再用一个从按钮位置出发、不断变大的圆形把它「挖空」——旧界面像水面被点开一样向四周退去。
 *
 * 抓图失败时直接切换，不影响可用性。
 *
 * @param origin 扩散圆心（主题按钮中心，根坐标系）；null 时回落到右上角
 * @param animate false 时主题直接切换、不抓图不扩散（对应「启动动画」关闭）。
 *   它是数据参数而不是选树条件，避免调用方用 if/else 包住整棵树导致子树被重建。
 */
@Composable
fun ThemeReveal(
    darkTheme: Boolean,
    origin: Offset?,
    durationMillis: Int = 560,
    animate: Boolean = true,
    content: @Composable (Boolean) -> Unit
) {
    ThemeReveal(
        darkTheme = darkTheme,
        originProvider = { origin },
        durationMillis = durationMillis,
        animate = animate,
        content = content
    )
}

@Composable
fun ThemeReveal(
    darkTheme: Boolean,
    originProvider: () -> Offset?,
    durationMillis: Int = 560,
    animate: Boolean = true,
    content: @Composable (Boolean) -> Unit
) {
    val view = LocalView.current
    var renderedDark by remember { mutableStateOf(darkTheme) }
    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    val holeRadiusState = remember { mutableFloatStateOf(0f) }
    var holeCenter by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(darkTheme) {
        if (darkTheme == renderedDark) return@LaunchedEffect
        if (!animate) {
            renderedDark = darkTheme
            snapshot = null
            return@LaunchedEffect
        }
        // 用 PixelCopy 从 GPU 抓当前帧（~10ms）。软件重绘整棵 Compose 树要 1s 以上，会明显卡顿。
        val bitmap = captureWindow(view)
        if (bitmap == null) {
            renderedDark = darkTheme
            snapshot = null
            return@LaunchedEffect
        }

        holeCenter = originProvider() ?: Offset(view.width * 0.85f, view.height * 0.12f)
        val maxRadius = hypot(
            max(holeCenter.x, view.width - holeCenter.x),
            max(holeCenter.y, view.height - holeCenter.y)
        ) + 48f

        val startRadius = view.resources.displayMetrics.density * 18f
        holeRadiusState.floatValue = startRadius
        snapshot = bitmap
        renderedDark = darkTheme
        try {
            animate(
                initialValue = startRadius,
                targetValue = maxRadius,
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                )
            ) { value, _ ->
                holeRadiusState.floatValue = value
            }
        } finally {
            snapshot = null
        }
    }

    // 动画协程或帧回调异常退出时，绝不能把旧界面快照永久盖在新界面上。
    LaunchedEffect(snapshot, durationMillis) {
        if (snapshot != null) {
            kotlinx.coroutines.delay(durationMillis + 500L)
            snapshot = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        content(renderedDark)

        val bitmap = snapshot
        if (bitmap != null) {
            RevealSnapshotOverlay(
                bitmap = bitmap,
                center = holeCenter,
                radiusProvider = { holeRadiusState.floatValue }
            )
        }
    }
}

@Composable
private fun RevealSnapshotOverlay(
    bitmap: ImageBitmap,
    center: Offset,
    radiusProvider: () -> Float
) {
    val clipPath = remember { Path().apply { fillType = PathFillType.NonZero } }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = Modifier
            .fillMaxSize()
            // 过渡期间吞掉点击，避免点到正在被「挖掉」的旧界面
            .pointerInput(Unit) { }
            .drawWithContent {
                val r = radiusProvider()
                if (r <= 0f) {
                    drawContent()
                } else {
                    clipPath.rewind()
                    clipPath.addOval(Rect(center = center, radius = r))
                    clipPath(clipPath, ClipOp.Difference) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
    )
}

/**
 * 抓当前窗口的一帧（PixelCopy，API 26+）。
 *
 * 不用 `View.drawToBitmap()`：那是软件重绘，1080×2400 要一秒以上，主题切换会明显卡住。
 */
private suspend fun captureWindow(view: View): ImageBitmap? = suspendCancellableCoroutine { cont ->
    val activity = view.context.findActivity()
    val window = activity?.window
    val width = view.width
    val height = view.height
    if (window == null || width <= 0 || height <= 0) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        PixelCopy.request(
            window,
            bitmap,
            { result ->
                if (result == PixelCopy.SUCCESS) {
                    cont.resume(bitmap.asImageBitmap())
                } else {
                    cont.resume(null)
                }
            },
            Handler(Looper.getMainLooper())
        )
    } catch (e: Exception) {
        android.util.Log.w("ThemeReveal", "pixelCopy 失败，直接切换主题", e)
        cont.resume(null)
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
