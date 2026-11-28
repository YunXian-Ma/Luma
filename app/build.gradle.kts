plugins {
    id("luma.android.application")
    id("luma.android.compose")
}

android {
    namespace = "com.luma.app"
    defaultConfig {
        applicationId = "com.luma.app"
        versionCode = 1
        versionName = "1.0.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:storage"))
    implementation(project(":core:data"))
    implementation(project(":core:media"))
    implementation(project(":core:image"))
    implementation(project(":service:worker"))
    implementation(project(":feature:camera"))
    implementation(project(":feature:gallery"))
    implementation(project(":feature:reveal"))
    implementation(project(":feature:studio-splitter"))
    implementation(project(":feature:studio-gif"))
    implementation(project(":feature:studio-video"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
