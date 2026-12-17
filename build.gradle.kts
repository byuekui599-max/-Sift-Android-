import org.gradle.api.GradleException
import org.gradle.api.artifacts.ProjectDependency

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// 编译期模块隔离检查任务：确保纯 Kotlin 契约层不依赖 Android SDK，且功能页面层不越权依赖底层实现或假数据层
tasks.register("verifyModuleIsolation") {
    group = "verification"
    description = "校验各 Gradle 模块之间的编译期依赖边界是否符合架构隔离规则"

    doLast {
        val pureKotlinModules = listOf(":core:common", ":core:contract", ":core:fake")
        val forbiddenAndroidPlugins = listOf("com.android.application", "com.android.library")

        // 1. 校验纯 Kotlin 模块严禁引入 Android 插件与 Android/AndroidX 外部依赖
        for (modulePath in pureKotlinModules) {
            val sub = project(modulePath)
            for (pluginId in forbiddenAndroidPlugins) {
                if (sub.plugins.hasPlugin(pluginId)) {
                    throw GradleException("模块 $modulePath 必须保持纯 Kotlin JVM，禁止应用 Android 插件: $pluginId")
                }
            }
            sub.configurations.forEach { config ->
                config.dependencies.forEach { dep ->
                    val group = dep.group ?: ""
                    if (group.startsWith("androidx.") || group.startsWith("com.android") || group == "android") {
                        throw GradleException("纯 Kotlin 模块 $modulePath 禁止引入 Android 依赖: $group:${dep.name} (位于配置 ${config.name})")
                    }
                    if (dep is ProjectDependency && dep.dependencyProject.path == ":core:impl") {
                        throw GradleException("纯 Kotlin 模块 $modulePath 禁止依赖 :core:impl")
                    }
                }
            }
        }

        // 2. 校验所有 :feature:* 模块严禁依赖 :core:impl 与 :core:fake
        subprojects
            .filter { it.path.startsWith(":feature:") }
            .forEach { featureProject ->
                featureProject.configurations.forEach { config ->
                    config.dependencies.filterIsInstance<ProjectDependency>().forEach { projectDep ->
                        val targetPath = projectDep.dependencyProject.path
                        if (targetPath == ":core:impl" || targetPath == ":core:fake") {
                            throw GradleException(
                                "功能模块 ${featureProject.path} 禁止直接依赖 $targetPath（必须仅通过 :core:contract 通信）"
                            )
                        }
                    }
                }
            }

        // 3. 校验全工程禁止出现任何 coil-network-* 组件，守住零联网底线
        allprojects.forEach { p ->
            p.configurations.forEach { config ->
                config.dependencies.forEach { dep ->
                    val name = dep.name
                    if (name.startsWith("coil-network")) {
                        throw GradleException("模块 ${p.path} 禁止引入网络图片组件 $name，违反零联网底线")
                    }
                }
            }
        }

        println("[OK] 模块隔离与零联网依赖校验全部通过。")
    }
}
