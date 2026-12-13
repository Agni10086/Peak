package com.peak.fitness.ui.components

import android.graphics.Region
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.domain.body.BodyHeat
import com.peak.fitness.domain.body.BodyMuscleSet
import com.peak.fitness.domain.body.BodyRegion
import com.peak.fitness.domain.body.BodyRegionMapping
import com.peak.fitness.domain.body.BodyView

internal val HighlightColor = Color(0xFF3DDC97)
internal val MuscleIdleColor = Color(0xFF39434E)
private val DecorativeColor = Color(0xFF1B222B)

/** 内置回退色阶（assets 解析失败时用），与数据里的 11 阶同风格。 */
private val FallbackHeatColors = listOf(
    Color(0xFF94A3B8), Color(0xFFFDE047), Color(0xFFFACC15), Color(0xFFEAB308),
    Color(0xFFFB923C), Color(0xFFF97316), Color(0xFFEA580C), Color(0xFFEF4444),
    Color(0xFFDC2626), Color(0xFFB91C1C), Color(0xFF7F1D1D)
)

private class Prepared(
    val region: BodyRegion,
    val path: Path,
    val androidPath: android.graphics.Path,
    val groups: Set<MuscleGroup>
)

private class Fit(val scale: Float, val translateX: Float, val translateY: Float)

private data class ViewBounds(val bounds: Rect)

/**
 * 人体肌肉图（原生 Compose 矢量渲染）。
 *
 * 几何来自 assets/body_muscles.json（Apache-2.0，89 个解剖区域，SVG 贝塞尔路径），
 * 由 PathParser 直接解析，不引入 JS / WebView / Flutter 运行时。
 * 肌群归属仍走 [BodyRegionMapping]（89 区域 → 19 项编码），所以既有高亮与筛选逻辑不变。
 *
 * @param highlight 需要高亮的肌群（当天要练的部位）
 * @param intensity 可选热力：肌群 → 0–10 强度，>0 时优先于高亮色着色
 * @param dimmed 非空时把不在其中的肌群淡下去（点肌群筛选时用；热力会盖住高亮色，靠透明度保住筛选可辨性）
 */
@Composable
fun MuscleMapView(
    view: MuscleView,
    highlight: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
    onMuscleClick: ((MuscleGroup) -> Unit)? = null,
    intensity: Map<MuscleGroup, Int> = emptyMap(),
    dimmed: Set<MuscleGroup> = emptySet()
) {
    val context = LocalContext.current
    val set: BodyMuscleSet = remember(context) {
        runCatching {
            context.assets.open("body_muscles.json").bufferedReader().use {
                BodyMuscleSet.parse(it.readText())
            }
        }.getOrElse { BodyMuscleSet(emptyList(), emptyList()) }
    }

    val prepared: Map<BodyView, List<Prepared>> = remember(set) {
        set.regions.groupBy { it.view }.mapValues { (_, regions) ->
            regions.mapNotNull { region ->
                runCatching {
                    val path: Path = PathParser().parsePathString(region.pathData).toPath()
                    Prepared(region, path, path.asAndroidPath(), BodyRegionMapping.groupsFor(region.id))
                }.getOrNull()
            }
        }
    }

    val viewBounds: Map<BodyView, Rect> = remember(prepared) {
        prepared.mapValues { (_, list) -> unionBounds(list.map { it.path }) }
    }

    val heatColors: List<Color> = remember(set) {
        set.intensityColors
            .mapNotNull { hex -> runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() }
            .ifEmpty { FallbackHeatColors }
    }

    Canvas(
        modifier = modifier.pointerInput(view, onMuscleClick, prepared, viewBounds) {
            detectTapGestures { tap ->
                val callback = onMuscleClick ?: return@detectTapGestures
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                if (w <= 0f || h <= 0f) return@detectTapGestures
                val hit = hitTest(tap, w, h, view, prepared, viewBounds) ?: return@detectTapGestures
                hit.groups.firstOrNull()?.let(callback)
            }
        }
    ) {
        val targets = layoutTargets(view, size.width, size.height)
        targets.forEach { (bodyView, target) ->
            val list = prepared[bodyView] ?: return@forEach
            val bounds = viewBounds[bodyView] ?: return@forEach
            val fit = fitTransform(bounds, target)
            withTransform({
                translate(fit.translateX, fit.translateY)
                scale(fit.scale, fit.scale, pivot = Offset.Zero)
            }) {
                // 装饰区域先铺底，肌群后画，保证肌肉盖在身体上
                list.filter { it.groups.isEmpty() }.forEach { drawPath(it.path, DecorativeColor) }
                list.filter { it.groups.isNotEmpty() }.forEach { p ->
                    drawPath(
                        path = p.path,
                        color = muscleColorFor(p.groups, highlight, intensity, heatColors),
                        alpha = muscleAlphaFor(p.groups, dimmed)
                    )
                }
            }
        }
    }
}

/** 淡下去的肌群保留多少不透明度，仍能看出身体轮廓。 */
internal const val DimmedAlpha = 0.28f

/**
 * 一个区域的着色优先级：热力（练过的量）> 高亮（今天要练）> 静默色。
 * 抽成函数以便单测，渲染层不再判断。
 */
internal fun muscleColorFor(
    groups: Set<MuscleGroup>,
    highlight: Set<MuscleGroup>,
    intensity: Map<MuscleGroup, Int>,
    heatColors: List<Color>
): Color {
    val level = groups.mapNotNull { intensity[it] }.maxOrNull() ?: 0
    if (level > 0 && heatColors.isNotEmpty()) {
        return heatColors[BodyHeat.colorIndex(level, heatColors.size)]
    }
    return if (groups.any { highlight.contains(it) }) HighlightColor else MuscleIdleColor
}

/** 筛选态：不在筛选集合里的肌群淡下去；没筛选时全部保持不透明。 */
internal fun muscleAlphaFor(groups: Set<MuscleGroup>, dimmed: Set<MuscleGroup>): Float {
    if (dimmed.isEmpty()) return 1f
    return if (groups.any { dimmed.contains(it) }) 1f else DimmedAlpha
}

private fun unionBounds(paths: List<Path>): Rect {
    if (paths.isEmpty()) return Rect(0f, 0f, 1f, 1f)
    var left = Float.MAX_VALUE
    var top = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    var bottom = -Float.MAX_VALUE
    paths.forEach { path ->
        val b = path.getBounds()
        if (b.isEmpty && b.width <= 0f && b.height <= 0f) return@forEach
        if (b.left < left) left = b.left
        if (b.top < top) top = b.top
        if (b.right > right) right = b.right
        if (b.bottom > bottom) bottom = b.bottom
    }
    if (right <= left || bottom <= top) return Rect(0f, 0f, 1f, 1f)
    return Rect(left, top, right, bottom)
}

private fun fitTransform(bounds: Rect, target: Rect): Fit {
    val bw = if (bounds.width > 0f) bounds.width else 1f
    val bh = if (bounds.height > 0f) bounds.height else 1f
    val scale = minOf(target.width / bw, target.height / bh)
    val tx = target.left + (target.width - bw * scale) / 2f - bounds.left * scale
    val ty = target.top + (target.height - bh * scale) / 2f - bounds.top * scale
    return Fit(scale, tx, ty)
}

/** 视图 → 画布分区：BOTH 时正背并排。 */
private fun layoutTargets(view: MuscleView, w: Float, h: Float): List<Pair<BodyView, Rect>> = when (view) {
    MuscleView.FRONT -> listOf(BodyView.FRONT to Rect(0f, 0f, w, h))
    MuscleView.BACK -> listOf(BodyView.BACK to Rect(0f, 0f, w, h))
    MuscleView.BOTH -> listOf(
        BodyView.FRONT to Rect(0f, 0f, w / 2f, h),
        BodyView.BACK to Rect(w / 2f, 0f, w, h)
    )
}

private fun hitTest(
    tap: Offset,
    width: Float,
    height: Float,
    view: MuscleView,
    prepared: Map<BodyView, List<Prepared>>,
    viewBounds: Map<BodyView, Rect>
): Prepared? {
    layoutTargets(view, width, height).forEach { (bodyView, target) ->
        if (!target.contains(tap)) return@forEach
        val list = prepared[bodyView] ?: return@forEach
        val bounds = viewBounds[bodyView] ?: return@forEach
        val fit = fitTransform(bounds, target)
        // 反算回数据坐标，直接用原始路径判定，避免为命中再复制一份变换后的路径
        val x = (tap.x - fit.translateX) / fit.scale
        val y = (tap.y - fit.translateY) / fit.scale
        list.asReversed().forEach { p ->
            if (p.groups.isEmpty()) return@forEach
            if (regionContains(p.androidPath, x, y)) return p
        }
    }
    return null
}

private fun regionContains(path: android.graphics.Path, x: Float, y: Float): Boolean {
    val bounds = android.graphics.RectF()
    path.computeBounds(bounds, true)
    if (!bounds.contains(x, y)) return false
    val clip = Region(
        bounds.left.toInt() - 1, bounds.top.toInt() - 1,
        bounds.right.toInt() + 1, bounds.bottom.toInt() + 1
    )
    val region = Region()
    region.setPath(path, clip)
    return region.contains(x.toInt(), y.toInt())
}