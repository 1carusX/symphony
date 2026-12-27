pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Symphony"

// 桌面构建只使用共享模块的 JVM 目标，不需要配置 Android 应用或下载 JNI 工具链。
if (!providers.gradleProperty("desktopOnly").orNull.toBoolean()) {
    include(":app", ":metaphony")
}
include(":core")
include(":i18n")
include(":shared-ui")
include(":desktop")
