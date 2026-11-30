plugins {
    id("luma.android.library")
}

android {
    namespace = "com.luma.core.image"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:workflow"))
    implementation(project(":core:common"))
    implementation(libs.androidx.core.ktx)
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    implementation(libs.mlkit.segmentation.selfie)
    testImplementation(libs.robolectric)
}
