import org.gradle.api.GradleException
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
val hasReleaseKeystore = keystorePropsFile.isFile &&
    !keystoreProps.getProperty("storeFile").isNullOrBlank() &&
    !keystoreProps.getProperty("storePassword").isNullOrBlank() &&
    !keystoreProps.getProperty("keyAlias").isNullOrBlank() &&
    !keystoreProps.getProperty("keyPassword").isNullOrBlank()

android {
    namespace = "com.phonespace.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.phonespace.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    // 正式版签名配置：从根目录 keystore.properties 动态读取，严禁把口令写死在构建脚本中
    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // 开启正式版代码压缩、混淆与资源裁剪，减小包体积并提升运行性能
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // 纯离线构建环境未缓存 Android Lint 分析引擎（lint-gradle），关闭 Release 阶段自动 lintVital 检查；
    // 仍完整保留模块隔离、单元测试、R8 混淆压缩、正式签名与零联网权限校验。
    lint {
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:contract"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:impl"))
    implementation(project(":core:fake"))

    implementation(project(":feature:dashboard"))
    implementation(project(":feature:apps"))
    implementation(project(":feature:files"))
    implementation(project(":feature:bills"))
    implementation(project(":feature:swipe"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    // 纯本地版 Coil 3：严禁加入 coil-network-*
    implementation(libs.coil.core)
    implementation(libs.coil.compose)
}

// 零联网权限自动化安检门：解析打包合并后的 AndroidManifest.xml，确保第三方库未偷偷引入 INTERNET 权限
tasks.register("verifyNoInternetPermission") {
    group = "verification"
    description = "检查 Debug 构建合并后的 AndroidManifest.xml，确保绝对不包含 INTERNET 权限"
    dependsOn("processDebugManifest")

    doLast {
        val manifestRoot = layout.buildDirectory.dir("intermediates/merged_manifest/debug").get().asFile
        val mergedManifest = manifestRoot.walkTopDown()
            .firstOrNull { it.isFile && it.name == "AndroidManifest.xml" }
            ?: throw GradleException("未找到合并后的 Debug AndroidManifest.xml，查找目录: ${manifestRoot.absolutePath}")

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(mergedManifest)
        val permissions = doc.getElementsByTagName("uses-permission")
        val foundPermissions = mutableListOf<String>()

        for (i in 0 until permissions.length) {
            val node = permissions.item(i)
            val attr = node.attributes.getNamedItem("android:name")
            if (attr != null) {
                foundPermissions.add(attr.nodeValue)
            }
        }

        if (foundPermissions.contains("android.permission.INTERNET")) {
            throw GradleException(
                "构建失败：合并后的 Manifest 中检测到 android.permission.INTERNET！清单路径: ${mergedManifest.absolutePath}"
            )
        }

        println("[OK] 合并后 Manifest 零联网校验通过。已声明权限列表: $foundPermissions")
    }
}

// 正式版零联网权限自动化安检门：解析 Release 合并后的 AndroidManifest.xml，确保正式包绝对不包含 INTERNET 权限
tasks.register("verifyReleaseNoInternetPermission") {
    group = "verification"
    description = "检查 Release 构建合并后的 AndroidManifest.xml，确保绝对不包含 INTERNET 权限"
    dependsOn("processReleaseManifest")

    doLast {
        val manifestRoot = layout.buildDirectory.dir("intermediates/merged_manifest/release").get().asFile
        val mergedManifest = manifestRoot.walkTopDown()
            .firstOrNull { it.isFile && it.name == "AndroidManifest.xml" }
            ?: throw GradleException("未找到合并后的 Release AndroidManifest.xml，查找目录: ${manifestRoot.absolutePath}")

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(mergedManifest)
        val permissions = doc.getElementsByTagName("uses-permission")
        val foundPermissions = mutableListOf<String>()

        for (i in 0 until permissions.length) {
            val node = permissions.item(i)
            val attr = node.attributes.getNamedItem("android:name")
            if (attr != null) {
                foundPermissions.add(attr.nodeValue)
            }
        }

        if (foundPermissions.contains("android.permission.INTERNET")) {
            throw GradleException(
                "正式版构建失败：合并后的 Release Manifest 中检测到 android.permission.INTERNET！清单路径: ${mergedManifest.absolutePath}"
            )
        }

        println("[OK] 正式版 Manifest 零联网校验通过。已声明权限列表: $foundPermissions")
    }
}
