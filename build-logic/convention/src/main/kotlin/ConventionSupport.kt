import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

/** 全工程统一的编译期 Android SDK 版本。 */
const val LUMA_COMPILE_SDK = 37
/** 全工程支持的最低 Android SDK 版本。 */
const val LUMA_MIN_SDK = 26
/** 应用模块的目标 Android SDK 版本。 */
const val LUMA_TARGET_SDK = 35

/** 获取 `gradle/libs.versions.toml` 对应的 VersionCatalog 实例。 */
val Project.versionCatalog: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/** 为所有 Android 模块配置统一的 SDK 版本与 Java 17 编译选项。 */
fun Project.configureAndroidCommon(extension: CommonExtension) {
    extension.apply {
        compileSdk = LUMA_COMPILE_SDK
        defaultConfig.minSdk = LUMA_MIN_SDK
        compileOptions.sourceCompatibility = JavaVersion.VERSION_17
        compileOptions.targetCompatibility = JavaVersion.VERSION_17
    }
}
