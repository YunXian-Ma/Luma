pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

rootProject.name = "Luma"

include(":app")
include(
    ":core:model",
    ":core:common",
    ":core:designsystem",
    ":core:database",
    ":core:storage",
    ":core:data",
    ":core:ui",
    ":core:camera",
    ":core:media",
    ":core:image",
    ":core:sensor",
)
include(
    ":feature:camera",
    ":feature:gallery",
    ":feature:reveal",
    ":feature:studio-splitter",
    ":feature:studio-gif",
    ":feature:studio-video",
    ":feature:settings",
)
include(
    ":service:worker",
)
