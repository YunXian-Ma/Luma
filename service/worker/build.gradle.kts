plugins {
    id("luma.android.library")
}

android {
    namespace = "com.luma.service.worker"
}

dependencies {
    api(project(":core:data"))
    implementation(libs.androidx.work.runtime.ktx)
}
