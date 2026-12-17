package com.phonespace.core.impl

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地离线滚动日志库（只写应用私有目录 filesDir/logs，绝不联网上传）。
 *
 * 设计要点：
 * 1. 双文件轮转（app.log + app.log.1），单文件上限 2.5MB，总计不超过 5MB，避免占用过多手机空间；
 * 2. 写入前强制脱敏：隐藏用户具体文件名与子目录，只保留顶层目录与统计数字，保护隐私；
 * 3. 导出时生成临时汇总文件供 Android FileProvider 分享。
 */
class LocalLogStore(
    private val context: Context,
) {
    private val logDir: File
        get() = File(context.filesDir, "logs").apply {
            if (!exists()) mkdirs()
        }

    private val activeFile: File
        get() = File(logDir, "app.log")

    private val backupFile: File
        get() = File(logDir, "app.log.1")

    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    /**
     * 写入一条已经脱敏的排障日志。
     */
    @Synchronized
    fun log(tag: String, message: String) {
        rotateIfNeeded()
        val sanitized = sanitizeSensitivePath(message)
        val line = "${timeFormat.format(Date())} [$tag] $sanitized\n"
        activeFile.appendText(line, Charsets.UTF_8)
    }

    /**
     * 准备一份可供用户通过系统分享导出的合并日志文件。
     */
    @Synchronized
    fun exportToShareableFile(): File {
        log("LogExport", "用户触发离线排障日志导出")
        val exportFile = File(logDir, "phonespace-diagnostic-export.txt")
        buildString {
            appendLine("=== 手机空间可视化工具 · 离线排障日志 ===")
            appendLine("导出时间: ${timeFormat.format(Date())}")
            appendLine("说明: 本日志文件已对个人目录深度脱敏，仅用于本地排障，App 无联网权限。")
            appendLine()
            if (backupFile.exists()) {
                appendLine("--- 历史轮转日志 ---")
                appendLine(backupFile.readText(Charsets.UTF_8))
            }
            if (activeFile.exists()) {
                appendLine("--- 当前日志 ---")
                appendLine(activeFile.readText(Charsets.UTF_8))
            }
        }.let { content ->
            exportFile.writeText(content, Charsets.UTF_8)
        }
        return exportFile
    }

    private fun rotateIfNeeded() {
        val current = activeFile
        if (current.exists() && current.length() >= MAX_SINGLE_FILE_BYTES) {
            if (backupFile.exists()) {
                backupFile.delete()
            }
            current.renameTo(backupFile)
        }
    }

    /**
     * 脱敏规则：把 /storage/emulated/0/顶层目录/后面具体路径 替换为 /storage/emulated/0/顶层目录/<hidden>，
     * 防止用户的照片名、聊天文件名或私有文档名出现在排障日志里。
     */
    private fun sanitizeSensitivePath(raw: String): String {
        val regex = Regex("""(/storage/emulated/\d+/[^/\s]+)/[^\s]+""")
        return regex.replace(raw) { match ->
            "${match.groupValues[1]}/<hidden>"
        }
    }

    private companion object {
        // 单文件最大 2.5MB，配合一份历史备份，总占用严格控制在 5MB 以内
        const val MAX_SINGLE_FILE_BYTES = 2_500_000L
    }
}
