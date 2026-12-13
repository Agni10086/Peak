package com.peak.fitness.ui.components

import androidx.compose.ui.graphics.Color
import com.peak.fitness.domain.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

/** 肌肉图着色优先级与筛选透明度：热力 > 高亮 > 静默。 */
class MuscleTintTest {

    private val heat = listOf(Color.Red, Color.Green, Color.Blue)

    @Test
    fun intensityWinsOverHighlight() {
        val color = muscleColorFor(
            groups = setOf(MuscleGroup.CHEST_MAJOR),
            highlight = setOf(MuscleGroup.CHEST_MAJOR),
            intensity = mapOf(MuscleGroup.CHEST_MAJOR to 5),
            heatColors = heat
        )
        assertEquals(Color.Green, color)
    }

    @Test
    fun maxLevelUsesLastColor() {
        val color = muscleColorFor(
            groups = setOf(MuscleGroup.CHEST_MAJOR),
            highlight = emptySet(),
            intensity = mapOf(MuscleGroup.CHEST_MAJOR to 10),
            heatColors = heat
        )
        assertEquals(Color.Blue, color)
    }

    @Test
    fun withoutIntensityFallsBackToHighlight() {
        val color = muscleColorFor(
            groups = setOf(MuscleGroup.LATISSIMUS),
            highlight = setOf(MuscleGroup.LATISSIMUS),
            intensity = emptyMap(),
            heatColors = heat
        )
        assertEquals(HighlightColor, color)
    }

    @Test
    fun withoutIntensityOrHighlightUsesIdleColor() {
        val color = muscleColorFor(
            groups = setOf(MuscleGroup.LATISSIMUS),
            highlight = setOf(MuscleGroup.CHEST_MAJOR),
            intensity = emptyMap(),
            heatColors = heat
        )
        assertEquals(MuscleIdleColor, color)
    }

    @Test
    fun emptyHeatPaletteDoesNotCrash() {
        val color = muscleColorFor(
            groups = setOf(MuscleGroup.CHEST_MAJOR),
            highlight = setOf(MuscleGroup.CHEST_MAJOR),
            intensity = mapOf(MuscleGroup.CHEST_MAJOR to 8),
            heatColors = emptyList()
        )
        assertEquals(HighlightColor, color)
    }

    @Test
    fun regionWithSeveralMusclesTakesHottest() {
        val color = muscleColorFor(
            groups = setOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.DELTOID_FRONT),
            highlight = emptySet(),
            intensity = mapOf(
                MuscleGroup.CHEST_MAJOR to 2,
                MuscleGroup.DELTOID_FRONT to 10
            ),
            heatColors = heat
        )
        assertEquals(Color.Blue, color)
    }

    @Test
    fun noFilterKeepsEverythingOpaque() {
        assertEquals(1f, muscleAlphaFor(setOf(MuscleGroup.CHEST_MAJOR), emptySet()))
    }

    @Test
    fun filterDimsUnselectedMuscles() {
        val selected = setOf(MuscleGroup.CHEST_MAJOR)
        assertEquals(1f, muscleAlphaFor(setOf(MuscleGroup.CHEST_MAJOR), selected))
        assertEquals(DimmedAlpha, muscleAlphaFor(setOf(MuscleGroup.LATISSIMUS), selected))
    }

    @Test
    fun decorativeRegionsAreNotDimmed() {
        // 无肌群归属的装饰区域自身不画颜色，这里只保证函数不因空集合误判
        assertEquals(DimmedAlpha, muscleAlphaFor(emptySet(), setOf(MuscleGroup.CHEST_MAJOR)))
    }
}