plugins {
    id("luma.android.feature")
}

android {
    namespace = "com.luma.feature.settings"
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.coil.compose)
}
