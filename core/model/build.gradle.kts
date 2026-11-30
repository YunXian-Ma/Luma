plugins {
    id("luma.kotlin.library")
}

dependencies {
    api(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
}
