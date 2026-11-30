import com.android.build.api.artifact.SingleArtifact
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

fun String.asBuildConfigLiteral(): String = "\"${replace("\\", "\\\\").replace("\"", "\\\"")}\""

val aiTextBaseUrl = providers.gradleProperty("luma.ai.textBaseUrl")
    .orElse(providers.gradleProperty("agnes.baseUrl")).orElse("").get()
val aiTextApiKey = providers.gradleProperty("luma.ai.textApiKey")
    .orElse(providers.gradleProperty("agnes.apiKey")).orElse("").get()
val aiTextModel = providers.gradleProperty("luma.ai.textModel")
    .orElse(providers.gradleProperty("agnes.textModel")).orElse("").get()
val aiImageBaseUrl = providers.gradleProperty("luma.ai.imageBaseUrl")
    .orElse(providers.gradleProperty("agnes.baseUrl")).orElse("").get()
val aiImageApiKey = providers.gradleProperty("luma.ai.imageApiKey")
    .orElse(providers.gradleProperty("agnes.apiKey")).orElse("").get()
val aiImageModel = providers.gradleProperty("luma.ai.imageModel")
    .orElse(providers.gradleProperty("agnes.imageModel")).orElse("").get()

plugins {
    id("luma.android.application")
    id("luma.android.compose")
}

androidComponents {
    onVariants { variant ->
        val name = variant.name
        val suffix = name.replaceFirstChar { it.uppercaseChar() }
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val verifyPrivacy = tasks.register("verify${suffix}Privacy") {
            group = "verification"
            description = "Restricts network access to debug builds and rejects unrelated sensitive permissions and telemetry."
            inputs.file(manifest)
            doLast {
                val factory = DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = true
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                    setFeature("http://xml.org/sax/features/external-general-entities", false)
                    setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                }
                val document = factory.newDocumentBuilder().parse(manifest.get().asFile)
                val namespace = "http://schemas.android.com/apk/res/android"
                val networkPermissions = setOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE")
                val forbiddenPermissions = setOf(
                    "android.permission.INTERNET",
                    "android.permission.ACCESS_NETWORK_STATE",
                    "android.permission.CHANGE_NETWORK_STATE",
                    "android.permission.SEND_SMS",
                    "android.permission.READ_SMS",
                    "android.permission.WRITE_SMS",
                    "android.permission.RECEIVE_SMS",
                    "android.permission.RECEIVE_MMS",
                    "android.permission.RECEIVE_WAP_PUSH",
                    "android.permission.REQUEST_INSTALL_PACKAGES",
                    "android.permission.INSTALL_PACKAGES",
                ).let { forbidden ->
                    if (variant.buildType == "debug") forbidden - networkPermissions else forbidden
                }
                val violations = mutableListOf<String>()
                val elements = document.getElementsByTagName("*")
                for (index in 0 until elements.length) {
                    val element = elements.item(index) as Element
                    val name = element.getAttributeNS(namespace, "name")
                    if (element.tagName.startsWith("uses-permission") && name in forbiddenPermissions) {
                        violations += "Forbidden permission: $name"
                    }
                    if (element.tagName in setOf("service", "receiver", "provider") &&
                        name.startsWith("com.google.android.datatransport.")
                    ) {
                        violations += "Telemetry component: $name"
                    }
                }
                val application = document.getElementsByTagName("application").item(0) as Element
                if (application.getAttributeNS(namespace, "allowBackup") != "false") {
                    violations += "Application backup must be disabled"
                }
                check(violations.isEmpty()) { violations.joinToString("\n", prefix = "Manifest privacy check failed:\n") }
                logger.lifecycle("$name: manifest privacy check passed")
            }
        }
        val guardedTasks = setOf("assemble$suffix", "package$suffix", "bundle$suffix", "check")
        tasks.matching { it.name in guardedTasks }.configureEach {
            dependsOn(verifyPrivacy)
        }
    }
}

android {
    namespace = "com.luma.app"
    defaultConfig {
        applicationId = "com.luma.app"
        versionCode = 1
        versionName = "1.0.0"
    }
    buildFeatures {
        buildConfig = true
    }
    buildTypes {
        debug {
            buildConfigField("String", "AI_TEXT_BASE_URL", aiTextBaseUrl.asBuildConfigLiteral())
            buildConfigField("String", "AI_TEXT_API_KEY", aiTextApiKey.asBuildConfigLiteral())
            buildConfigField("String", "AI_TEXT_MODEL", aiTextModel.asBuildConfigLiteral())
            buildConfigField("String", "AI_IMAGE_BASE_URL", aiImageBaseUrl.asBuildConfigLiteral())
            buildConfigField("String", "AI_IMAGE_API_KEY", aiImageApiKey.asBuildConfigLiteral())
            buildConfigField("String", "AI_IMAGE_MODEL", aiImageModel.asBuildConfigLiteral())
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "AI_TEXT_BASE_URL", "\"\"")
            buildConfigField("String", "AI_TEXT_API_KEY", "\"\"")
            buildConfigField("String", "AI_TEXT_MODEL", "\"\"")
            buildConfigField("String", "AI_IMAGE_BASE_URL", "\"\"")
            buildConfigField("String", "AI_IMAGE_API_KEY", "\"\"")
            buildConfigField("String", "AI_IMAGE_MODEL", "\"\"")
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
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
}
