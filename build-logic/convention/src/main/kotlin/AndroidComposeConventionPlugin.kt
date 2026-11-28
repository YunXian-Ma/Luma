import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Adds Compose compiler plus the shared Compose dependency set. Apply after an Android plugin. */
class AndroidComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        val extension = extensions.findByName("android") as com.android.build.api.dsl.CommonExtension
        extension.buildFeatures.compose = true
        dependencies {
            add("implementation", platform(versionCatalog.findLibrary("androidx-compose-bom").get()))
            add("implementation", versionCatalog.findBundle("compose").get())
            add("implementation", versionCatalog.findLibrary("androidx-compose-ui-tooling-preview").get())
        }
    }
}
