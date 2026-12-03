import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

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
            description = "Allows image-model network access while rejecting unrelated sensitive permissions and telemetry."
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
                val permittedNetworkPermissions = buildSet {
                    add("android.permission.INTERNET")
                    if (variant.buildType == "debug") add("android.permission.ACCESS_NETWORK_STATE")
                }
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
                ) - permittedNetworkPermissions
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    defaultConfig {
        applicationId = "com.luma.app"
        versionCode = 1
        versionName = "1.0.0"
    }
    buildFeatures {
        buildConfig = true
    }
    // Phone security scanners flag the shared "CN=Android Debug" certificate, so every build installed on a
    // device is signed with Luma's own key from the git-ignored signing/ folder when it is present.
    val signingProperties = rootProject.file("signing/signing.properties")
    val lumaSigning = if (signingProperties.isFile) {
        val props = Properties().apply { signingProperties.inputStream().use { load(it) } }
        signingConfigs.create("luma") {
            storeFile = rootProject.file("signing/${props.getProperty("storeFile")}")
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
    } else {
        null
    }
    buildTypes {
        debug {
            lumaSigning?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            isDebuggable = false
            signingConfig = lumaSigning ?: signingConfigs.getByName("debug")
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

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(project(":core:ui"))
}
