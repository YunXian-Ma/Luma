plugins {
    id("luma.android.library")
}

android {
    namespace = "com.luma.core.creation"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    api(project(":core:workflow"))
    api(project(":core:model"))
    api(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.schema.generator.json)
    testImplementation(libs.robolectric)
}
