package com.phonespace.core.impl.knowledge

import com.phonespace.core.contract.AppCleanGuide
import com.phonespace.core.contract.FolderExplanation
import com.phonespace.core.contract.FolderRiskLevel
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
private data class FolderDictionaryDto(
    val folderKey: String,
    val displayName: String,
    val whatIsInside: String,
    val commonSource: String,
    val deleteImpact: String,
    val riskLevel: String,
)

@Serializable
private data class AppCleanGuideDto(
    val packageName: String,
    val appName: String,
    val category: String,
    val oneLinePath: String,
    val safetyNote: String,
)

/**
 * 静态离线知识资产加载器：读取内置的“文件夹人话百科”与“头部软件清理攻略”。
 *
 * 为什么用 ClassLoader 读取 resources/knowledge 下的 JSON 文件：
 * 既能让 Android 真机 APK 直接打包进字节码资源，又能让纯 JVM 单元测试 100% 复用同一份真实 JSON 做校验。
 */
class KnowledgeAssetRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private val folderMap: Map<String, FolderExplanation> by lazy {
        loadFolderDictionary().associateBy { it.folderKey.lowercase(Locale.US) }
    }

    private val appGuides: List<AppCleanGuide> by lazy {
        loadAppCleanGuides()
    }

    private val appGuideMap: Map<String, AppCleanGuide> by lazy {
        appGuides.associateBy { it.packageName }
    }

    fun explainFolder(folderNameOrPath: String): FolderExplanation {
        val cleanName = folderNameOrPath
            .trimEnd('/', '\\')
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .ifEmpty { folderNameOrPath }

        // 特殊处理路径中直接命中 /Android/data 或 /Android/obb
        val lowerPath = folderNameOrPath.replace('\\', '/').lowercase(Locale.US)
        if (lowerPath.contains("/android/data") || lowerPath.contains("/android/obb")) {
            return FolderExplanation(
                folderKey = cleanName,
                displayName = "$cleanName（系统隔离私有目录）",
                whatIsInside = "各类软件存放内部缓存、聊天资源或大型游戏数据包的地方。",
                commonSource = "Android 系统强制按软件隔离管理",
                deleteImpact = "Android 11+ 系统已经把这里锁定保护，本工具不会也无法直接改动；建议去「应用」页查看占用并按软件内攻略清理。",
                riskLevel = FolderRiskLevel.SYSTEM_PROTECTED,
                isExactMatch = true,
            )
        }

        val hit = folderMap[cleanName.lowercase(Locale.US)]
        if (hit != null) return hit

        return FolderExplanation(
            folderKey = cleanName,
            displayName = cleanName,
            whatIsInside = "这是某个第三方软件或系统工具自己建立的文件夹，里面可能放着软件下载的素材、导出文档或临时缓存。",
            commonSource = "曾安装或正在使用的手机软件",
            deleteImpact = "如果不认识它的名字，建议先点进去看里面是不是只有临时小文件或旧缓存，确认里面没有重要照片或文档后再决定删不删。",
            riskLevel = FolderRiskLevel.CAUTION_APP_DATA,
            isExactMatch = false,
        )
    }

    fun getCleanGuide(packageName: String): AppCleanGuide? = appGuideMap[packageName]

    fun listAllCleanGuides(): List<AppCleanGuide> = appGuides

    /** 供单元测试直接校验内置知识库条数和字段完整性 */
    fun loadedFolderCount(): Int = folderMap.size

    private fun loadFolderDictionary(): List<FolderExplanation> {
        val stream = javaClass.classLoader?.getResourceAsStream("knowledge/folder_dictionary.json")
            ?: error("缺少内置资源 knowledge/folder_dictionary.json")
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val dtos = json.decodeFromString<List<FolderDictionaryDto>>(raw)
        return dtos.map { dto ->
            FolderExplanation(
                folderKey = dto.folderKey,
                displayName = dto.displayName,
                whatIsInside = dto.whatIsInside,
                commonSource = dto.commonSource,
                deleteImpact = dto.deleteImpact,
                riskLevel = runCatching { FolderRiskLevel.valueOf(dto.riskLevel) }
                    .getOrDefault(FolderRiskLevel.CAUTION_APP_DATA),
                isExactMatch = true,
            )
        }
    }

    private fun loadAppCleanGuides(): List<AppCleanGuide> {
        val stream = javaClass.classLoader?.getResourceAsStream("knowledge/app_clean_guides.json")
            ?: error("缺少内置资源 knowledge/app_clean_guides.json")
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val dtos = json.decodeFromString<List<AppCleanGuideDto>>(raw)
        return dtos.map { dto ->
            AppCleanGuide(
                packageName = dto.packageName,
                appName = dto.appName,
                category = dto.category,
                oneLinePath = dto.oneLinePath,
                safetyNote = dto.safetyNote,
            )
        }
    }
}
