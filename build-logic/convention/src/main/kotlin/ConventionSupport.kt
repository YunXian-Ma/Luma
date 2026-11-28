import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

const val LUMA_COMPILE_SDK = 37
const val LUMA_MIN_SDK = 26
const val LUMA_TARGET_SDK = 35

val Project.versionCatalog: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/** Shared SDK / Java level for every Android module. */
fun Project.configureAndroidCommon(extension: CommonExtension) {
    extension.apply {
        compileSdk = LUMA_COMPILE_SDK
        defaultConfig.minSdk = LUMA_MIN_SDK
        compileOptions.sourceCompatibility = JavaVersion.VERSION_17
        compileOptions.targetCompatibility = JavaVersion.VERSION_17
    }
}
