plugins {
    id("luma.android.library")
    id("luma.android.compose")
}

android {
    namespace = "com.luma.core.ui"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:workflow"))
    implementation(libs.coil.compose)
}
