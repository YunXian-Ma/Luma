import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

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
