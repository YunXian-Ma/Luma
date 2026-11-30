plugins {
    id("luma.android.feature")
}

android {
    namespace = "com.luma.feature.camera"
}

dependencies {
    implementation(project(":core:sensor"))
    implementation(project(":core:workflow"))
    implementation(project(":core:creation"))
    implementation(project(":core:storage"))
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.video)
    implementation(libs.androidx.camera.view)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlinx.serialization.json)
}
