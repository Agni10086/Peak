package com.peak.fitness.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import com.peak.fitness.domain.MuscleBody
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView

private val HighlightColor = Color(0xFF3DDC97)
private val BodyColor = Color(0xFF1B222B)

/** 按画布尺寸把归一化坐标转成 Path。 */
private fun regionPaths(view: MuscleView, size: Size): List<Pair<MuscleGroup, Path>> =
    MuscleBody.regionsFor(view).map { region ->
        val path = Path()
        region.points.forEachIndexed { index, (nx, ny) ->
            val x = nx * size.width
            val y = ny * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        region.group to path
    }

@Composable
fun MuscleMapView(
    view: MuscleView,
    highlight: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
    onMuscleClick: ((MuscleGroup) -> Unit)? = null
) {
    Canvas(
        modifier = modifier.pointerInput(view, onMuscleClick) {
            detectTapGestures { tap ->
                val callback = onMuscleClick ?: return@detectTapGestures
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                if (w <= 0f || h <= 0f) return@detectTapGestures
                val group = MuscleBody.hitTest(view, tap.x / w, tap.y / h)
                group?.let { callback(it) }
            }
        }
    ) {
        val w = size.width
        val h = size.height

        // 人体轮廓（淡色底），保证肌肉块有依附的形体
        drawCircle(BodyColor, radius = w * 0.075f, center = Offset(w * 0.5f, h * 0.08f))
        drawRoundRect(
            BodyColor,
            topLeft = Offset(w * 0.33f, h * 0.16f),
            size = Size(w * 0.34f, h * 0.36f),
            cornerRadius = CornerRadius(w * 0.09f)
        )
        listOf(0.16f, 0.72f).forEach { x ->
            drawRoundRect(
                BodyColor,
                topLeft = Offset(w * x, h * 0.18f),
                size = Size(w * 0.12f, h * 0.36f),
                cornerRadius = CornerRadius(w * 0.06f)
            )
            drawRoundRect(
                BodyColor,
                topLeft = Offset(w * x, h * 0.53f),
                size = Size(w * 0.12f, h * 0.40f),
                cornerRadius = CornerRadius(w * 0.06f)
            )
        }

        // 肌群块
        regionPaths(view, size).forEach { (group, path) ->
            val active = highlight.contains(group)
            drawPath(path = path, color = if (active) HighlightColor else Color(0xFF39434E))
        }
    }
}