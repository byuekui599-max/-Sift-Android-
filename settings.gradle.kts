pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PhoneSpace"

include(":app")
include(":core:common")
include(":core:contract")
include(":core:impl")
include(":core:fake")
include(":core:designsystem")
include(":feature:dashboard")
include(":feature:apps")
include(":feature:files")
include(":feature:bills")
include(":feature:swipe")
include(":feature:settings")
