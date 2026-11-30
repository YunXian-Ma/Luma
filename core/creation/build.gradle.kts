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
    api(libs.kotlinx.coroutines.core)
    implementation(project(":core:storage"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.schema.generator.json)
    implementation(libs.openai.client)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    testImplementation(libs.robolectric)
    testImplementation(libs.ktor.client.mock)
}
