plugins {
    id("luma.android.library")
}

android {
    namespace = "com.luma.core.storage"
}

dependencies {
    implementation(project(":core:common"))
    implementation(libs.androidx.core.ktx)
}
