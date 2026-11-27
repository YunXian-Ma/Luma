plugins {
    id("luma.android.library")
    id("luma.android.compose")
}

android {
    namespace = "com.luma.core.designsystem"
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.video)
}
