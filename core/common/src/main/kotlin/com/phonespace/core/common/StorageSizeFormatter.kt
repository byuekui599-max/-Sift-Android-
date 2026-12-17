package com.phonespace.core.common

import java.util.Locale
import kotlin.math.abs

/**
 * 拆分后的容量显示结果：方便界面层把数字（如 "256.0"）和单位（如 "GB"）用不同字号排版。
 *
 * @property valueText 数值部分文本（含符号，如 "1.5" 或 "-350"）
 * @property unitText 单位部分文本（"B" / "KB" / "MB" / "GB" / "TB"）
 * @property bytes 原始字节数，便于后续继续做比较或排序
 */
data class FormattedSize(
    val valueText: String,
    val unitText: String,
    val bytes: Long,
)

/**
 * 手机空间体积格式化工具。
 *
 * 约定：
 * 1. 所有体积在内存、数据库与接口中统一保存为 Long 字节数；
 * 2. 显示时统一采用 **1000 进制**（1 KB = 1000 B，1 GB = 1,000,000,000 B），
 *    与 Android 11+ 系统“设置 → 存储”的标称容量换算口径完全一致，防止对账差出几十 GB。
 */
object StorageSizeFormatter {

    // 采用 1000 进制（SI 十进制单位），与手机厂商标称容量及 Android 系统设置保持一致
    private const val UNIT_STEP = 1000.0
    private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

    /**
     * 将非负或任意字节数格式化为完整文本，例如 "1.50 GB" 或 "512 B"。
     */
    fun format(bytes: Long): String {
        val structured = formatStructured(bytes)
        return "${structured.valueText} ${structured.unitText}"
    }

    /**
     * 将字节数拆分为“数值 + 单位”结构化对象，便于界面做大小字号对比。
     */
    fun formatStructured(bytes: Long): FormattedSize {
        val isNegative = bytes < 0L
        // 注意 Long.MIN_VALUE 取绝对值会溢出，转为 Double 再取 abs 最安全
        val absDouble = abs(bytes.toDouble())
        if (absDouble < UNIT_STEP) {
            val intBytes = if (bytes == Long.MIN_VALUE) "9223372036854775808" else abs(bytes).toString()
            val signed = if (isNegative) "-$intBytes" else intBytes
            return FormattedSize(valueText = signed, unitText = "B", bytes = bytes)
        }

        var value = absDouble
        var unitIndex = 0
        while (value >= UNIT_STEP && unitIndex < UNITS.lastIndex) {
            value /= UNIT_STEP
            unitIndex++
        }

        // 整数或 B/KB 级别尽量简洁，MB/GB/TB 保留合理小数位且去掉无意义的末尾 0
        val pattern = when {
            unitIndex == 1 && value >= 100.0 -> "%.0f"
            value >= 100.0 -> "%.1f"
            else -> "%.2f"
        }
        val rawNumber = String.format(Locale.US, pattern, value)
        val trimmedNumber = if (rawNumber.contains('.')) {
            rawNumber.trimEnd('0').trimEnd('.')
        } else {
            rawNumber
        }
        val signedNumber = if (isNegative) "-$trimmedNumber" else trimmedNumber
        return FormattedSize(
            valueText = signedNumber,
            unitText = UNITS[unitIndex],
            bytes = bytes,
        )
    }

    /**
     * 格式化空间变化差值（用于账单模块），正数强制带 "+"，负数带 "-"，0 返回 "0 B"。
     */
    fun formatSignedDelta(deltaBytes: Long): String {
        if (deltaBytes == 0L) return "0 B"
        val prefix = if (deltaBytes > 0L) "+" else "-"
        val absBytes = if (deltaBytes == Long.MIN_VALUE) Long.MAX_VALUE else abs(deltaBytes)
        val structured = formatStructured(absBytes)
        return "$prefix${structured.valueText} ${structured.unitText}"
    }
}
