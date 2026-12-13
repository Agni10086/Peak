package com.peak.fitness.data.update

/** 一次启动检查的结论类型。 */
enum class UpdateCheckKind { NEW_VERSION, UP_TO_DATE, FAILED }

/**
 * 启动检查结果记录。
 *
 * 存下来的目的：启动检查是静默的，用户看到"没弹窗"时分不清是「已是最新」
 * 还是「检查失败」。把每次结果落一条，「关于」页就能自证检查确实跑过。
 *
 * 存储格式：`类型|tag|时间戳|详情`。详情（失败原因）放在最后一段，
 * 因为它本身可能含 "|"，这样解析时用 limit=4 就能把剩余内容整段吞掉，
 * 不会像放在中间那样把时间戳切碎。
 */
data class UpdateCheckRecord(
    val kind: UpdateCheckKind,
    val tag: String,
    val detail: String,
    val checkedAtMillis: Long
) {

    fun toStorage(): String =
        listOf(kind.name, tag, checkedAtMillis.toString(), detail).joinToString("|")

    companion object {

        fun parse(raw: String?): UpdateCheckRecord? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split("|", limit = 4)
            if (parts.size < 4) return null
            val kind = runCatching { UpdateCheckKind.valueOf(parts[0]) }.getOrNull() ?: return null
            val at = parts[2].toLongOrNull() ?: return null
            return UpdateCheckRecord(kind = kind, tag = parts[1], detail = parts[3], checkedAtMillis = at)
        }

        fun from(outcome: CheckOutcome, atMillis: Long): UpdateCheckRecord = when (outcome) {
            is CheckOutcome.NewVersion ->
                UpdateCheckRecord(UpdateCheckKind.NEW_VERSION, outcome.info.tag, "", atMillis)
            CheckOutcome.UpToDate ->
                UpdateCheckRecord(UpdateCheckKind.UP_TO_DATE, "", "", atMillis)
            is CheckOutcome.Failed ->
                UpdateCheckRecord(UpdateCheckKind.FAILED, "", outcome.message, atMillis)
        }
    }
}