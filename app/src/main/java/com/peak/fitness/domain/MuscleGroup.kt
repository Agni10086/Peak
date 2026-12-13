package com.peak.fitness.domain

/**
 * 固定肌群编码表（PRD 附录 A，共 19 项）。
 * 数据库、提示词、渲染三处共用同一套编码，不允许出现表外命名。
 */
enum class MuscleView { FRONT, BACK, BOTH }

enum class MuscleGroup(val code: String, val cnName: String, val view: MuscleView) {
    CHEST_MAJOR("chest_major", "胸大肌", MuscleView.FRONT),
    DELTOID_FRONT("deltoid_front", "三角肌前束", MuscleView.FRONT),
    DELTOID_SIDE("deltoid_side", "三角肌中束", MuscleView.FRONT),
    DELTOID_REAR("deltoid_rear", "三角肌后束", MuscleView.BACK),
    BICEPS("biceps", "肱二头肌", MuscleView.FRONT),
    FOREARM("forearm", "前臂肌群", MuscleView.BOTH),
    ABS("abs", "腹直肌", MuscleView.FRONT),
    OBLIQUES("obliques", "腹斜肌", MuscleView.FRONT),
    QUADRICEPS("quadriceps", "股四头肌", MuscleView.FRONT),
    ADDUCTORS("adductors", "内收肌群", MuscleView.FRONT),
    TRAPEZIUS("trapezius", "斜方肌", MuscleView.BACK),
    RHOMBOID("rhomboid", "菱形肌", MuscleView.BACK),
    LATISSIMUS("latissimus", "背阔肌", MuscleView.BACK),
    ERECTOR_SPINAE("erector_spinae", "竖脊肌", MuscleView.BACK),
    TRICEPS("triceps", "肱三头肌", MuscleView.BACK),
    GLUTEUS("gluteus", "臀大肌", MuscleView.BACK),
    HAMSTRINGS("hamstrings", "腘绳肌", MuscleView.BACK),
    CALF("calf", "腓肠肌", MuscleView.BACK),
    SOLEUS("soleus", "比目鱼肌", MuscleView.BACK);

    companion object {
        private val byCode: Map<String, MuscleGroup> = entries.associateBy { it.code }

        fun fromCode(code: String): MuscleGroup? = byCode[code]

        fun isValid(code: String): Boolean = byCode.containsKey(code)

        fun allCodes(): List<String> = entries.map { it.code }

        /** 把任意文本（含中文名或编码）解析为编码；无法识别返回 null。 */
        fun resolve(token: String): MuscleGroup? {
            val t = token.trim()
            byCode[t]?.let { return it }
            return entries.firstOrNull { it.cnName == t }
        }
    }
}