plugins {
    id("luma.android.feature")
}

android {
    namespace = "com.luma.feature.gallery"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation(project(":core:image"))
    testImplementation(libs.robolectric)
}
