plugins {
    id("luma.android.feature")
}

android {
    namespace = "com.luma.feature.reveal"
}

dependencies {
    implementation(project(":service:ads"))
}
