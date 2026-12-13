package com.peak.fitness.domain.body

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 解剖几何数据（来源：[emmorts/body-muscles] v2.1.1 的 `/data.json`，Apache-2.0）。
 *
 * 只取「几何 + 强度色阶」，不带任何 JS/DOM 依赖：本文件是纯 Kotlin 解析，
 * 渲染由 Compose 的 PathParser 完成。原始数据与 NOTICE 都在 assets 里。
 *
 * 为什么不用 React/Flutter 组件：本项目是原生 Kotlin + Compose，组件运行不起来；
 * 而几何数据与平台无关，可以原生复用。
 */
enum class BodyView { FRONT, BACK }

/** 一个解剖区域。[pathData] 是标准 SVG path 字符串（M/L/Q/C/Z）。 */
data class BodyRegion(
    val id: String,
    val view: BodyView,
    val pathData: String
)

data class BodyMuscleSet(
    val regions: List<BodyRegion>,
    val intensityColors: List<String>
) {

    fun regionsOf(view: BodyView): List<BodyRegion> = regions.filter { it.view == view }

    companion object {

        private val json = Json { ignoreUnknownKeys = true }

        /** 解析失败时返回空集合，由调用方决定回退（不崩溃）。 */
        fun parse(raw: String): BodyMuscleSet = runCatching {
            val data = json.decodeFromString(RawBodyData.serializer(), raw)
            val regions = buildList {
                data.frontMuscles.forEach { add(it.toRegion(BodyView.FRONT)) }
                data.backMuscles.forEach { add(it.toRegion(BodyView.BACK)) }
            }.filter { it.pathData.isNotBlank() }
            BodyMuscleSet(regions = regions, intensityColors = data.intensityColors)
        }.getOrElse { BodyMuscleSet(emptyList(), emptyList()) }

        private fun RawRegion.toRegion(view: BodyView) = BodyRegion(
            id = id,
            // 以所在列表为准：数据里的 view 字段与列表一致，但列表是权威来源
            view = view,
            pathData = path
        )
    }
}

@Serializable
internal data class RawBodyData(
    val schemaVersion: Int = 1,
    val intensityColors: List<String> = emptyList(),
    val frontMuscles: List<RawRegion> = emptyList(),
    val backMuscles: List<RawRegion> = emptyList()
)

@Serializable
internal data class RawRegion(
    val id: String = "",
    val name: String = "",
    val view: String = "",
    val path: String = ""
)