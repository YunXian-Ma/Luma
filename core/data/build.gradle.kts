plugins {
    id("luma.android.library")
}

android {
    namespace = "com.luma.core.data"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:database"))
    api(project(":core:storage"))
    implementation(project(":core:media"))
    api(project(":core:image"))
    api(project(":core:creation"))
    api(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.robolectric)
}
