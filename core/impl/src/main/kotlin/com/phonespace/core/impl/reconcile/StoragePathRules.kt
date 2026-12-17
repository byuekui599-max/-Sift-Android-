package com.phonespace.core.impl.reconcile

import com.phonespace.core.contract.StorageFileCategory
import java.util.Locale

/**
 * 公共存储路径规则、稀疏文件物理占用校准与文件大类分类工具（纯 Kotlin，可直接跑 JVM 单测）。
 */
object StoragePathRules {

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng", "raw", "avif",
    )
    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mov", "mkv", "avi", "flv", "webm", "3gp", "m4v", "ts",
    )
    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "aac", "flac", "wav", "ogg", "m4a", "opus", "wma", "amr",
    )
    private val DOCUMENT_EXTENSIONS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "rtf", "epub",
    )
    private val ARCHIVE_EXTENSIONS = setOf(
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz",
    )

    /** 常用文件扩展名到标准 MIME 类型的内置映射表（兜底系统 MimeTypeMap 在部分 ROM 缺失的格式） */
    private val EXTENSION_MIME_MAP: Map<String, String> = mapOf(
        // 图片
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "gif" to "image/gif",
        "bmp" to "image/bmp",
        "dng" to "image/x-adobe-dng",
        "raw" to "image/x-raw",
        "avif" to "image/avif",
        // 视频
        "mp4" to "video/mp4",
        "mov" to "video/quicktime",
        "mkv" to "video/x-matroska",
        "avi" to "video/x-msvideo",
        "flv" to "video/x-flv",
        "webm" to "video/webm",
        "3gp" to "video/3gpp",
        "m4v" to "video/x-m4v",
        "ts" to "video/mp2t",
        // 音频
        "mp3" to "audio/mpeg",
        "aac" to "audio/aac",
        "flac" to "audio/flac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "m4a" to "audio/mp4",
        "opus" to "audio/opus",
        "wma" to "audio/x-ms-wma",
        "amr" to "audio/amr",
        // 文档与文本
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "csv" to "text/csv",
        "rtf" to "application/rtf",
        "epub" to "application/epub+zip",
        "json" to "application/json",
        "xml" to "application/xml",
        "html" to "text/html",
        // 安装包与压缩包
        "apk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "tar" to "application/x-tar",
        "gz" to "application/gzip",
        "bz2" to "application/x-bzip2",
        "xz" to "application/x-xz",
        "tgz" to "application/gzip",
    )

    /** 常见等价 MIME 别名组，解决不同第三方 App 传参不统一的问题 */
    private val MIME_ALIAS_GROUPS: List<Set<String>> = listOf(
        setOf("application/zip", "application/x-zip-compressed", "application/x-zip"),
        setOf("application/vnd.rar", "application/x-rar-compressed", "application/x-rar"),
        setOf("application/x-7z-compressed", "application/7z"),
        setOf("application/gzip", "application/x-gzip"),
        setOf("application/vnd.android.package-archive", "application/apk"),
        setOf("text/markdown", "text/x-markdown"),
        setOf("text/csv", "text/comma-separated-values", "application/csv"),
    )

    /**
     * 判断公共存储遍历时是否必须跳过该路径。
     *
     * 防坑原因：
     * Android 11+ 即使授予所有文件权限，也无法读取其他 App 的 /Android/data 与 /Android/obb，
     * 即使本 App 自己的私有目录可读，也必须整体跳过——因为这些空间已经计入 StorageStatsManager 的
     * App 数据账目中，如果不跳过会导致同一批文件被算两遍，严重破坏总账平衡。
     */
    fun shouldSkipPublicPath(rootPath: String, targetPath: String): Boolean {
        val normalizedRoot = rootPath.trimEnd('/', '\\').replace('\\', '/')
        val normalizedTarget = targetPath.trimEnd('/', '\\').replace('\\', '/')
        if (normalizedRoot.isEmpty() || !normalizedTarget.startsWith(normalizedRoot, ignoreCase = true)) {
            return false
        }

        val relative = normalizedTarget.removePrefix(normalizedRoot).trimStart('/')
        val lowerRelative = relative.lowercase(Locale.US)
        return lowerRelative == "android/data" ||
            lowerRelative.startsWith("android/data/") ||
            lowerRelative == "android/obb" ||
            lowerRelative.startsWith("android/obb/")
    }

    /**
     * 判断文件名是否属于 Android MediaStore 回收站残留文件（通常以 .trashed- 开头）。
     */
    fun isTrashedName(name: String): Boolean {
        return name.startsWith(".trashed-", ignoreCase = true)
    }

    /**
     * 校准文件的真实磁盘占用字节数（解决 .thumbnails/.thumbdata* 稀疏文件“虚胖”问题）。
     *
     * @param logicalBytes `stat.st_size`（文件声明的逻辑大小）
     * @param blockBytes `stat.st_blocks * 512L`（文件在闪存上实际占用的块字节数）
     */
    fun resolveDiskSizeBytes(logicalBytes: Long, blockBytes: Long): Long {
        if (logicalBytes <= 0L) return 0L
        // 防小文件误判：部分闪存文件系统（如 f2fs/ext4 inline_data）会把 <= 4KB 小文件直接内联在 inode 中，
        // 此时 st_blocks 可能为 0，不能把正常小文件误算成 0 字节。
        if (logicalBytes <= 4096L) return logicalBytes
        // 若实际分配块字节数明显小于逻辑大小，说明存在空洞（典型场景是相册 .thumbdata 稀疏索引文件）
        if (blockBytes in 0L until logicalBytes) {
            return blockBytes
        }
        return logicalBytes
    }

    /**
     * 根据扩展名、MIME 类型和回收站标记归入统一业务分类。
     */
    fun classifyExtension(
        extension: String,
        mimeType: String? = null,
        isTrashed: Boolean = false,
    ): StorageFileCategory {
        if (isTrashed) return StorageFileCategory.TRASHED

        val ext = extension.trimStart('.').lowercase(Locale.US)
        if (ext == "apk") return StorageFileCategory.APK
        if (ext in IMAGE_EXTENSIONS) return StorageFileCategory.IMAGE
        if (ext in VIDEO_EXTENSIONS) return StorageFileCategory.VIDEO
        if (ext in AUDIO_EXTENSIONS) return StorageFileCategory.AUDIO
        if (ext in DOCUMENT_EXTENSIONS) return StorageFileCategory.DOCUMENT
        if (ext in ARCHIVE_EXTENSIONS) return StorageFileCategory.ARCHIVE

        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            mime.startsWith("image/") -> StorageFileCategory.IMAGE
            mime.startsWith("video/") -> StorageFileCategory.VIDEO
            mime.startsWith("audio/") -> StorageFileCategory.AUDIO
            mime == "application/vnd.android.package-archive" -> StorageFileCategory.APK
            mime.startsWith("text/") || mime == "application/pdf" -> StorageFileCategory.DOCUMENT
            else -> StorageFileCategory.OTHER
        }
    }

    /**
     * 安全提取路径中的扩展名（不含点号），忽略隐藏文件前导点。
     */
    fun extractExtension(fileName: String): String {
        val lastDot = fileName.lastIndexOf('.')
        if (lastDot <= 0 || lastDot == fileName.lastIndex) return ""
        return fileName.substring(lastDot + 1)
    }

    /**
     * 校验目标路径是否严格处于公共存储根目录内部（且不属于系统受保护私有目录）。
     *
     * 防护重点：
     * 1. 强制要求以 "$root/" 开头，防止 `/storage/emulated/0` 与 `/storage/emulated/00` 前缀撞车，也防止误操作根目录本身；
     * 2. 拒绝路径中包含 `..` 或 `.` 跳转片段，拦截路径穿越攻击；
     * 3. 联动 [shouldSkipPublicPath]，绝对拦截 `/Android/data` 与 `/Android/obb`。
     */
    fun isWithinPublicRoot(rootPath: String, targetPath: String): Boolean {
        val normalizedRoot = rootPath.trimEnd('/', '\\').replace('\\', '/')
        val normalizedTarget = targetPath.trimEnd('/', '\\').replace('\\', '/')
        if (normalizedRoot.isEmpty() || normalizedTarget.isEmpty()) return false

        // 必须严格位于 root 之下，不能等于 root 本身，也不能前缀撞车
        if (!normalizedTarget.startsWith("$normalizedRoot/", ignoreCase = true)) {
            return false
        }

        val relative = normalizedTarget.substring(normalizedRoot.length + 1)
        if (relative.isEmpty()) return false

        // 检查每一段路径，不允许出现 ".." 或 "." 等相对跳转
        val segments = relative.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            return false
        }

        return !shouldSkipPublicPath(normalizedRoot, normalizedTarget)
    }

    /**
     * 根据文件名或完整路径推导标准 MIME 类型。
     * 优先询问可选的系统查找器（如 MimeTypeMap），再查内置常用映射表，最后回退到 [fallback]。
     */
    fun resolveMimeType(
        fileNameOrPath: String,
        systemMimeLookup: ((String) -> String?)? = null,
        fallback: String = "application/octet-stream",
    ): String {
        val fileName = fileNameOrPath.replace('\\', '/').substringAfterLast('/')
        val ext = extractExtension(fileName).lowercase(Locale.US)
        if (ext.isEmpty()) return fallback

        val fromSystem = systemMimeLookup?.invoke(ext)?.trim()?.lowercase(Locale.US)
        if (!fromSystem.isNullOrEmpty()) return fromSystem

        return EXTENSION_MIME_MAP[ext] ?: fallback
    }

    /**
     * 为批量转发的多个文件计算最精确的公共 MIME 类型：
     * - 空集合或跨大类混合（如图片 + PDF）返回通配类型（`star/star`）；
     * - 所有文件 MIME 完全一致返回该具体 MIME（如 "application/pdf"）；
     * - 同主类型不同子类型（如 "image/jpeg" + "image/png"）返回主类型通配（如 image 通配）。
     */
    fun resolveCommonMimeType(mimeTypes: Collection<String>): String {
        val cleaned = mimeTypes.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return "*/*"

        val distinct = cleaned.distinct()
        if (distinct.size == 1) return distinct.first()

        val primaryTypes = distinct.map { it.substringBefore('/') }.distinct()
        if (primaryTypes.size == 1) {
            val primary = primaryTypes.first()
            if (primary.isNotEmpty() && primary != "*") {
                return "$primary/*"
            }
        }
        return "*/*"
    }

    /**
     * 判断某个文件是否符合调用方传入的 MIME 过滤列表。
     * 支持精确匹配、主类型通配符以及常见等价 MIME 别名（如 zip / rar / apk）。
     */
    fun matchesMimeFilter(
        fileMimeType: String,
        extension: String,
        acceptedMimeTypes: List<String>,
    ): Boolean {
        val cleanedFilters = acceptedMimeTypes
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
        if (cleanedFilters.isEmpty() || cleanedFilters.any { it == "*/*" || it == "*" }) {
            return true
        }

        val effectiveMime = fileMimeType.trim().lowercase(Locale.US).ifEmpty {
            resolveMimeType("file.${extension.trimStart('.')}")
        }
        val filePrimary = effectiveMime.substringBefore('/')

        return cleanedFilters.any { filter ->
            when {
                filter == effectiveMime -> true
                filter.endsWith("/*") -> {
                    val filterPrimary = filter.removeSuffix("/*")
                    filterPrimary.isNotEmpty() && filterPrimary == filePrimary
                }
                else -> areEquivalentMimeTypes(effectiveMime, filter)
            }
        }
    }

    /**
     * 根据第三方软件传入的 MIME 列表推导唯一最适合默认打开的分类大类；
     * 若包含多种大类或通配全部类型，返回 null 表示不限定单一分类。
     */
    fun suggestCategoryForMimeTypes(acceptedMimeTypes: List<String>): StorageFileCategory? {
        val cleaned = acceptedMimeTypes
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
        if (cleaned.isEmpty() || cleaned.any { it == "*/*" || it == "*" }) {
            return null
        }

        val mapped = cleaned.map { mime -> mapSingleMimeToCategory(mime) ?: return null }.distinct()
        return if (mapped.size == 1) mapped.first() else null
    }

    /**
     * 收集从直接父目录 [parentPath] 逐级向上直到 [rootPath]（不含根目录本身）的全部祖先目录路径。
     * 用于删除公共文件后精确扣减每一层 `dir_summary` 统计。
     */
    fun collectAncestorDirectories(rootPath: String, parentPath: String): List<String> {
        val normalizedRoot = rootPath.trimEnd('/', '\\').replace('\\', '/')
        val normalizedParent = parentPath.trimEnd('/', '\\').replace('\\', '/')
        if (normalizedRoot.isEmpty() || normalizedParent.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        var current = normalizedParent
        while (current.length > normalizedRoot.length &&
            current.startsWith("$normalizedRoot/", ignoreCase = true)
        ) {
            result.add(current)
            val slashIdx = current.lastIndexOf('/')
            if (slashIdx <= normalizedRoot.length) break
            current = current.substring(0, slashIdx)
        }
        return result
    }

    private fun areEquivalentMimeTypes(mimeA: String, mimeB: String): Boolean {
        if (mimeA == mimeB) return true
        return MIME_ALIAS_GROUPS.any { group -> mimeA in group && mimeB in group }
    }

    private fun mapSingleMimeToCategory(mime: String): StorageFileCategory? {
        return when {
            mime.startsWith("image/") -> StorageFileCategory.IMAGE
            mime.startsWith("video/") -> StorageFileCategory.VIDEO
            mime.startsWith("audio/") -> StorageFileCategory.AUDIO
            mime == "application/vnd.android.package-archive" || mime == "application/apk" -> StorageFileCategory.APK
            mime in setOf(
                "application/zip",
                "application/x-zip-compressed",
                "application/x-zip",
                "application/vnd.rar",
                "application/x-rar-compressed",
                "application/x-rar",
                "application/x-7z-compressed",
                "application/7z",
                "application/x-tar",
                "application/gzip",
                "application/x-gzip",
                "application/x-bzip2",
                "application/x-xz",
            ) -> StorageFileCategory.ARCHIVE
            mime.startsWith("text/") ||
                mime == "application/pdf" ||
                mime == "application/msword" ||
                mime == "application/vnd.ms-excel" ||
                mime == "application/vnd.ms-powerpoint" ||
                mime == "application/rtf" ||
                mime == "application/epub+zip" ||
                mime.startsWith("application/vnd.openxmlformats-officedocument.") -> StorageFileCategory.DOCUMENT
            else -> null
        }
    }
}
