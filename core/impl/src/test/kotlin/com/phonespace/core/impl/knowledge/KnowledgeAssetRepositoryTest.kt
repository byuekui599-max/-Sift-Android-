package com.phonespace.core.impl.knowledge

import com.phonespace.core.contract.FolderRiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验内置文件夹百科 JSON 与头部软件清理攻略 JSON 完整可反序列化，且核心词条无空字段。
 */
class KnowledgeAssetRepositoryTest {

    @Test
    fun `folder dictionary loads all core folders and protects Android private paths`() {
        val repo = KnowledgeAssetRepository()
        assertTrue(repo.loadedFolderCount() >= 20)

        val dcim = repo.explainFolder("/storage/emulated/0/DCIM")
        assertTrue(dcim.isExactMatch)
        assertTrue(dcim.whatIsInside.isNotBlank())
        assertTrue(dcim.deleteImpact.isNotBlank())

        val androidData = repo.explainFolder("/storage/emulated/0/Android/data/com.tencent.mm")
        assertEquals(FolderRiskLevel.SYSTEM_PROTECTED, androidData.riskLevel)

        val unknown = repo.explainFolder("/storage/emulated/0/SomeRandomAppCache")
        assertFalse(unknown.isExactMatch)
        assertTrue(unknown.whatIsInside.isNotBlank())
    }

    @Test
    fun `app clean guides include top apps with non-empty paths`() {
        val repo = KnowledgeAssetRepository()
        val guides = repo.listAllCleanGuides()
        assertTrue(guides.size >= 10)

        val wechat = repo.getCleanGuide("com.tencent.mm")
        assertNotNull(wechat)
        assertTrue(wechat!!.oneLinePath.contains("存储空间"))
        assertTrue(wechat.safetyNote.isNotBlank())
    }
}
