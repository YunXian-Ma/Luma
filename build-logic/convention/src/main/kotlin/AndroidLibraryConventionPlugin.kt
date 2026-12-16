import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Android 库模块约定插件，统一配置序列化、公共 SDK/Java 版本以及协程与测试基础依赖。 */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
        extensions.configure<LibraryExtension> {
            configureAndroidCommon(this)
        }
        dependencies {
            add("implementation", versionCatalog.findLibrary("kotlinx-coroutines-android").get())
            add("testImplementation", versionCatalog.findLibrary("junit").get())
        }
    }
}
