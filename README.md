# 去芜 QuWu

### 让 Android 手机空间一目了然的本地离线存储管理工具

手机提示“存储空间不足”，却很难说清空间到底被谁占用；面对 `DCIM`、`Android`、`Download` 等目录，也不知道哪些内容能删、哪些受系统保护。

**去芜**是一款面向 Android 11 及以上用户的本地存储管理与清理工具。它用直白的图表、账单和清理指引，帮助用户看懂空间去向，并在尊重 Android 权限边界的前提下安全释放空间。项目不要求 Root，不申请联网权限，扫描与分析均在设备本地完成。

> 当前版本：**v1.0.0**。安装包可从 [GitHub Releases](https://github.com/byuekui599-max/-Sift-Android-/releases/latest) 下载。

## 核心能力

- **空间总览与目录透视**：用占比图、归属关系图和目录树展示容量构成，并提供常见文件夹的通俗解释、数据来源和风险标注。
- **应用三笔账**：通过系统接口分别统计应用本体、私有数据和缓存占用，帮助定位真正的空间大户，并提供跳转系统应用信息页和常见应用清理指引的安全入口。
- **空间变化账单**：自动记录轻量快照，将字节变化翻译成容易理解的增占说明，帮助发现持续膨胀的应用和目录。
- **分类找文件与下载清理**：按图片、视频、音频、文档、安装包、压缩包等类型检索和排序，并辅助识别下载残留与重复文件。
- **滑卡整理相册**：在全屏卡片流中标记保留或删除，支持连拍、相似和模糊图片筛选、批量提交、回收站还原及彻底删除确认。
- **透明与本地优先**：严格区分公共文件与受系统保护的私有空间；不破解、不越权读取应用私有目录，也不收集或上传用户文件。

## 支持范围

| 项目 | 说明 |
| --- | --- |
| 最低系统版本 | Android 11（API 30） |
| 编译与目标版本 | compileSdk / targetSdk 35 |
| 设备要求 | 无需 Root、无需 Shizuku |
| 不支持的平台 | HarmonyOS NEXT 等非 Android 系统 |

## 隐私与权限

去芜在 Manifest 中显式移除了 `android.permission.INTERNET`，并提供 Gradle 校验任务检查合并后的 Manifest，避免第三方依赖意外引入联网权限。完整说明见 [隐私说明](PRIVACY.md)。

| 权限 | 用途 |
| --- | --- |
| `MANAGE_EXTERNAL_STORAGE` | 完整扫描公共存储目录并按类型检索文件 |
| `PACKAGE_USAGE_STATS` | 通过系统接口统计应用本体、私有数据与缓存体积 |
| `QUERY_ALL_PACKAGES` | 列出已安装应用，并判断下载目录中的安装包是否仍对应已安装应用 |
| `MANAGE_MEDIA` | Android 12+ 可选权限；授权后批量移入回收站可减少重复系统确认框 |

应用不会读取或修改其他应用的 `/data/data`、`/Android/data`、`/Android/obb` 私有目录；这些空间只通过 Android 系统统计接口展示。

## 技术栈

Kotlin 2 · Jetpack Compose · Material 3 · Room · WorkManager · Coroutines / Flow · MediaStore · StorageStatsManager · Gradle 多模块架构

项目通过编译期约束保持核心层与界面层隔离：

| 模块 | 职责 |
| --- | --- |
| `:core:contract` | 纯 Kotlin 业务接口、数据模型、分页模型与系统操作凭证 |
| `:core:common` | 体积格式化、分页等通用能力 |
| `:core:impl` | MediaStore、StorageStatsManager、Room、WorkManager 等真实 Android 实现 |
| `:core:fake` | 可切换多种容量与授权状态的纯 Kotlin 测试数据工厂 |
| `:core:designsystem` | Compose 主题、颜色、动效和通用组件 |
| `:feature:*` | 概览、应用、账单、找文件、滑卡、设置等功能界面 |
| `:app` | 应用入口、导航壳与容器装配 |

## 本地构建

环境要求：

- JDK 17
- Android SDK Platform 35
- Android SDK Build-Tools 35.0.0

Windows：

```powershell
.\gradlew.bat :app:assembleDebug
```

Linux / macOS：

```bash
chmod +x ./gradlew
./gradlew :app:assembleDebug
```

构建正式版：

```powershell
.\gradlew.bat :app:assembleRelease
```

如果根目录不存在 `keystore.properties`，Gradle 会生成未签名的 Release 包。需要签名时，请在本地创建已被 `.gitignore` 忽略的 `keystore.properties`，并写入 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。**签名密钥、口令和 `keystore.properties` 不应提交到仓库。**

## 验证命令

```powershell
.\gradlew.bat :verifyModuleIsolation :core:common:test :core:fake:test :core:impl:testDebugUnitTest :app:verifyNoInternetPermission :app:assembleDebug
```

其中 `:verifyModuleIsolation` 检查模块依赖边界与网络图片库依赖，`:app:verifyNoInternetPermission` 检查合并后的 Manifest 不包含 `INTERNET` 权限。

## 项目文档

- [产品与设计说明](docs/项目介绍.md)
- [v1.0.0 发布说明](docs/RELEASE_NOTES_v1.0.0.md)
- [隐私说明](PRIVACY.md)

## 已知边界

- 回收站中的媒体在系统保留期内仍占用空间；需要立即释放空间时，用户可在应用内执行彻底删除并二次确认。
- 不同厂商系统可能限制后台任务；应用会在重新打开时检查并按需补拍轻量账单快照。
- 应用不会尝试绕过 Android 的私有目录隔离，也不会提供伪科学的内存清理功能。

## 许可证

本项目采用 [MIT License](LICENSE) 开源。你可以使用、修改和分发本项目，但需要保留原版权声明和许可声明；软件按“现状”提供，不附带担保。

