pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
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
    ":core:media",
    ":core:worker",
    ":core:ads",
)
include(
    ":feature:camera",
    ":feature:gallery",
    ":feature:reveal",
    ":feature:studio-splitter",
    ":feature:studio-gif",
    ":feature:studio-video",
)
