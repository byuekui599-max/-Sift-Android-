package com.phonespace.core.impl.provider

import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.media.ThumbnailUtils
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.util.Size
import android.webkit.MimeTypeMap
import com.phonespace.core.contract.StorageFileCategory
import com.phonespace.core.impl.db.FileIndexDao
import com.phonespace.core.impl.db.SpaceDatabase
import com.phonespace.core.impl.reconcile.StoragePathRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream

/**
 * 第三方软件文件上传“通道一”：Android 标准 Storage Access Framework (SAF) 文档提供器。
 *
 * 作用与体验：
 * 当任意第三方 App（浏览器、网盘、邮件、社交软件的“上传文件”）调用系统标准文件选择器时，
 * 左侧来源栏会自动出现「手机空间 · 找文件」，点开即可按 7 大分类、公共目录或全局关键词直接选文件上传，
 * 全程只读暴露公共存储文件，不接触受系统保护的私有目录或回收站条目。
 */
class PhoneSpaceDocumentsProvider : DocumentsProvider() {

    private val defaultRootProjection = arrayOf(
        Root.COLUMN_ROOT_ID,
        Root.COLUMN_FLAGS,
        Root.COLUMN_ICON,
        Root.COLUMN_TITLE,
        Root.COLUMN_SUMMARY,
        Root.COLUMN_DOCUMENT_ID,
        Root.COLUMN_MIME_TYPES,
        Root.COLUMN_AVAILABLE_BYTES,
    )

    private val defaultDocumentProjection = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_SIZE,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_LAST_MODIFIED,
        Document.COLUMN_FLAGS,
        Document.COLUMN_SUMMARY,
    )

    private data class VirtualCategoryEntry(
        val category: StorageFileCategory,
        val displayName: String,
    )

    private val virtualCategories = listOf(
        VirtualCategoryEntry(StorageFileCategory.IMAGE, "图片"),
        VirtualCategoryEntry(StorageFileCategory.VIDEO, "视频"),
        VirtualCategoryEntry(StorageFileCategory.AUDIO, "音频"),
        VirtualCategoryEntry(StorageFileCategory.DOCUMENT, "文档"),
        VirtualCategoryEntry(StorageFileCategory.APK, "安装包 (APK)"),
        VirtualCategoryEntry(StorageFileCategory.ARCHIVE, "压缩包"),
        VirtualCategoryEntry(StorageFileCategory.OTHER, "其他文件"),
    )

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val ctx = context ?: return MatrixCursor(projection ?: defaultRootProjection)
        val result = MatrixCursor(projection ?: defaultRootProjection)
        val rootDir = Environment.getExternalStorageDirectory()
        val availableBytes = runCatching { rootDir.usableSpace }.getOrDefault(0L)

        // 动态读取宿主应用名与图标资源，确保系统文件选择器侧边栏正确显示「去芜 · 找文件」与应用图标
        val appLabel = runCatching {
            ctx.applicationInfo.loadLabel(ctx.packageManager)?.toString()?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "去芜"

        result.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ROOT_ID)
            add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_SEARCH)
            add(Root.COLUMN_ICON, ctx.applicationInfo.icon)
            add(Root.COLUMN_TITLE, "$appLabel · 找文件")
            add(Root.COLUMN_SUMMARY, "按分类与目录快速选取公共文件")
            add(Root.COLUMN_DOCUMENT_ID, DOC_ID_ROOT)
            add(Root.COLUMN_MIME_TYPES, "*/*")
            add(Root.COLUMN_AVAILABLE_BYTES, availableBytes)
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: defaultDocumentProjection)
        when {
            documentId == DOC_ID_ROOT -> includeRootFolderRow(result)
            documentId.startsWith(PREFIX_CATEGORY) -> {
                val catName = documentId.removePrefix(PREFIX_CATEGORY)
                val entry = virtualCategories.firstOrNull { it.category.name == catName }
                    ?: throw FileNotFoundException("未知分类节点: $documentId")
                includeCategoryRow(result, entry)
            }

            documentId.startsWith(PREFIX_DIR) -> {
                val dirPath = documentId.removePrefix(PREFIX_DIR)
                val dir = resolveSafeDirectory(dirPath)
                    ?: throw FileNotFoundException("目录不可访问或受系统保护: $documentId")
                val rootPath = publicRootCanonicalPath()
                val label = if (dir.canonicalPath.equals(rootPath, ignoreCase = true)) {
                    "公共存储目录"
                } else {
                    dir.name
                }
                includeDiskDirectoryRow(result, dir, displayNameOverride = label)
            }

            documentId.startsWith(PREFIX_FILE) -> {
                val filePath = documentId.removePrefix(PREFIX_FILE)
                val file = resolveSafeFile(filePath)
                    ?: throw FileNotFoundException("文件不可访问或已不存在: $documentId")
                includeDiskFileRow(result, file)
            }

            else -> throw FileNotFoundException("无效的文档标识: $documentId")
        }
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val result = MatrixCursor(projection ?: defaultDocumentProjection)
        val ctx = context ?: return result
        val rootPath = publicRootCanonicalPath()

        when {
            parentDocumentId == DOC_ID_ROOT -> {
                virtualCategories.forEach { includeCategoryRow(result, it) }
                val rootDir = File(rootPath)
                if (rootDir.exists() && rootDir.isDirectory) {
                    includeDiskDirectoryRow(result, rootDir, displayNameOverride = "全部目录（公共存储）")
                }
            }

            parentDocumentId.startsWith(PREFIX_CATEGORY) -> {
                val catName = parentDocumentId.removePrefix(PREFIX_CATEGORY)
                val cat = runCatching { StorageFileCategory.valueOf(catName) }.getOrNull() ?: return result
                val dao = SpaceDatabase.getInstance(ctx).fileIndexDao()
                val indexed = runBlocking(Dispatchers.IO) {
                    queryIndexedCategoryFiles(dao, cat)
                }
                indexed.forEach { filePath ->
                    val safeFile = resolveSafeFile(filePath)
                    if (safeFile != null) {
                        includeDiskFileRow(result, safeFile)
                    }
                }
            }

            parentDocumentId.startsWith(PREFIX_DIR) -> {
                val dirPath = parentDocumentId.removePrefix(PREFIX_DIR)
                val dir = resolveSafeDirectory(dirPath) ?: return result
                val children = dir.listFiles()?.toList().orEmpty()
                    .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))

                for (child in children) {
                    val canonical = runCatching { child.canonicalPath }.getOrNull() ?: continue
                    if (!StoragePathRules.isWithinPublicRoot(rootPath, canonical)) continue
                    if (StoragePathRules.isTrashedName(child.name)) continue
                    val canonicalFile = File(canonical)
                    if (canonicalFile.isDirectory) {
                        includeDiskDirectoryRow(result, canonicalFile)
                    } else if (canonicalFile.isFile && canonicalFile.canRead()) {
                        includeDiskFileRow(result, canonicalFile)
                    }
                }
            }
        }
        return result
    }

    override fun querySearchDocuments(
        rootId: String,
        query: String,
        projection: Array<out String>?,
    ): Cursor {
        val result = MatrixCursor(projection ?: defaultDocumentProjection)
        val ctx = context ?: return result
        if (rootId != ROOT_ID) return result

        val keyword = query.trim()
        if (keyword.isEmpty()) return result

        val dao = SpaceDatabase.getInstance(ctx).fileIndexDao()
        val matchedPaths = runBlocking(Dispatchers.IO) {
            val meta = dao.getScanMeta()
            if (meta == null || meta.activeGeneration <= 0L) {
                emptyList()
            } else {
                dao.queryNonTrashedFiles(
                    generation = meta.activeGeneration,
                    keyword = keyword,
                    sortMode = "MODIFIED_DESC",
                    limit = MAX_SEARCH_RESULTS,
                    offset = 0,
                ).map { it.path }
            }
        }

        matchedPaths.forEach { path ->
            val safeFile = resolveSafeFile(path)
            if (safeFile != null) {
                includeDiskFileRow(result, safeFile)
            }
        }
        return result
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        // 安全底线：第三方文件上传仅允许只读打开，严禁通过此 Provider 写入或覆盖用户文件
        if (mode != "r") {
            throw SecurityException("手机空间只允许以只读方式读取所选公共文件")
        }
        if (signal?.isCanceled == true) {
            throw FileNotFoundException("请求已取消")
        }
        if (!documentId.startsWith(PREFIX_FILE)) {
            throw FileNotFoundException("只能打开具体文件: $documentId")
        }
        val filePath = documentId.removePrefix(PREFIX_FILE)
        val file = resolveSafeFile(filePath)
            ?: throw FileNotFoundException("文件不可访问或已不存在: $documentId")

        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun openDocumentThumbnail(
        documentId: String,
        sizeHint: Point?,
        signal: CancellationSignal?,
    ): AssetFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("Context 不可用")
        if (signal?.isCanceled == true) throw FileNotFoundException("缩略图请求已取消")
        if (!documentId.startsWith(PREFIX_FILE)) throw FileNotFoundException("不支持为目录生成缩略图")

        val filePath = documentId.removePrefix(PREFIX_FILE)
        val file = resolveSafeFile(filePath) ?: throw FileNotFoundException("文件不可访问: $documentId")
        val mime = resolveFileMime(file)
        if (!mime.startsWith("image/") && !mime.startsWith("video/")) {
            throw FileNotFoundException("非图片/视频文件无需缩略图")
        }

        val thumbDir = File(ctx.cacheDir, "doc_thumbs").apply { mkdirs() }
        pruneThumbnailCacheIfNeeded(thumbDir)

        val cacheKey = "${file.canonicalPath.hashCode()}_${file.lastModified()}_${file.length()}.jpg"
        val thumbFile = File(thumbDir, cacheKey)

        if (!thumbFile.exists()) {
            val targetWidth = (sizeHint?.x ?: DEFAULT_THUMB_PX).coerceIn(128, MAX_THUMB_PX)
            val targetHeight = (sizeHint?.y ?: DEFAULT_THUMB_PX).coerceIn(128, MAX_THUMB_PX)
            val bitmap = createThumbBitmap(file, mime, targetWidth, targetHeight)
                ?: throw FileNotFoundException("缩略图解码失败")
            try {
                FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
            } finally {
                bitmap.recycle()
            }
        }

        val pfd = ParcelFileDescriptor.open(thumbFile, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0L, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private suspend fun queryIndexedCategoryFiles(
        dao: FileIndexDao,
        category: StorageFileCategory,
    ): List<String> {
        val meta = dao.getScanMeta() ?: return emptyList()
        if (meta.activeGeneration <= 0L) return emptyList()
        return dao.queryRecentFilesByCategory(
            generation = meta.activeGeneration,
            category = category.name,
            limit = MAX_CATEGORY_CHILDREN,
        ).map { it.path }
    }

    private fun includeRootFolderRow(cursor: MatrixCursor) {
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, DOC_ID_ROOT)
            add(Document.COLUMN_DISPLAY_NAME, "手机空间 · 找文件")
            add(Document.COLUMN_SIZE, 0L)
            add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            add(Document.COLUMN_LAST_MODIFIED, System.currentTimeMillis())
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SUMMARY, "选择文件分类或浏览公共目录")
        }
    }

    private fun includeCategoryRow(cursor: MatrixCursor, entry: VirtualCategoryEntry) {
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, "$PREFIX_CATEGORY${entry.category.name}")
            add(Document.COLUMN_DISPLAY_NAME, entry.displayName)
            add(Document.COLUMN_SIZE, 0L)
            add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            add(Document.COLUMN_LAST_MODIFIED, System.currentTimeMillis())
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SUMMARY, "按「${entry.displayName}」筛选公共文件")
        }
    }

    private fun includeDiskDirectoryRow(
        cursor: MatrixCursor,
        dir: File,
        displayNameOverride: String? = null,
    ) {
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, "$PREFIX_DIR${dir.canonicalPath}")
            add(Document.COLUMN_DISPLAY_NAME, displayNameOverride ?: dir.name)
            add(Document.COLUMN_SIZE, 0L)
            add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            add(Document.COLUMN_LAST_MODIFIED, dir.lastModified())
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SUMMARY, dir.parentFile?.name ?: "公共存储")
        }
    }

    private fun includeDiskFileRow(cursor: MatrixCursor, file: File) {
        val mime = resolveFileMime(file)
        val flags = if (mime.startsWith("image/") || mime.startsWith("video/")) {
            Document.FLAG_SUPPORTS_THUMBNAIL
        } else {
            0
        }
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, "$PREFIX_FILE${file.canonicalPath}")
            add(Document.COLUMN_DISPLAY_NAME, file.name)
            add(Document.COLUMN_SIZE, maxOf(0L, file.length()))
            add(Document.COLUMN_MIME_TYPE, mime)
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            add(Document.COLUMN_FLAGS, flags)
            add(Document.COLUMN_SUMMARY, file.parentFile?.name ?: "")
        }
    }

    private fun resolveFileMime(file: File): String {
        return StoragePathRules.resolveMimeType(
            fileNameOrPath = file.name,
            systemMimeLookup = { ext -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) },
        )
    }

    private fun publicRootCanonicalPath(): String {
        val rootDir = Environment.getExternalStorageDirectory()
        return runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath).trimEnd('/', '\\')
    }

    private fun resolveSafeDirectory(rawPath: String): File? {
        val rootPath = publicRootCanonicalPath()
        val dir = File(rawPath)
        val canonical = runCatching { dir.canonicalPath }.getOrNull() ?: return null
        val allowed = canonical.equals(rootPath, ignoreCase = true) ||
            StoragePathRules.isWithinPublicRoot(rootPath, canonical)
        if (!allowed) return null
        val canonicalDir = File(canonical)
        if (!canonicalDir.exists() || !canonicalDir.isDirectory || !canonicalDir.canRead()) return null
        return canonicalDir
    }

    private fun resolveSafeFile(rawPath: String): File? {
        val rootPath = publicRootCanonicalPath()
        val file = File(rawPath)
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return null
        if (!StoragePathRules.isWithinPublicRoot(rootPath, canonical)) return null
        val canonicalFile = File(canonical)
        if (StoragePathRules.isTrashedName(canonicalFile.name)) return null
        if (!canonicalFile.exists() || !canonicalFile.isFile || !canonicalFile.canRead()) return null
        return canonicalFile
    }

    private fun createThumbBitmap(file: File, mime: String, width: Int, height: Int): Bitmap? {
        return if (mime.startsWith("video/")) {
            runCatching {
                ThumbnailUtils.createVideoThumbnail(file, Size(width, height), null)
            }.getOrNull()
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxOrig <= 0) return null
            val targetMax = maxOf(width, height)
            var sample = 1
            while (maxOrig / (sample * 2) >= targetMax) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
        }
    }

    private fun pruneThumbnailCacheIfNeeded(thumbDir: File) {
        val files = thumbDir.listFiles() ?: return
        if (files.size <= MAX_THUMB_CACHE_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_THUMB_CACHE_FILES)
            .forEach { runCatching { it.delete() } }
    }

    private companion object {
        const val ROOT_ID = "phonespace_find_files"
        const val DOC_ID_ROOT = "root"
        const val PREFIX_CATEGORY = "cat:"
        const val PREFIX_DIR = "dir:"
        const val PREFIX_FILE = "file:"
        const val MAX_CATEGORY_CHILDREN = 500
        const val MAX_SEARCH_RESULTS = 200
        const val DEFAULT_THUMB_PX = 384
        const val MAX_THUMB_PX = 512
        const val MAX_THUMB_CACHE_FILES = 150
    }
}
