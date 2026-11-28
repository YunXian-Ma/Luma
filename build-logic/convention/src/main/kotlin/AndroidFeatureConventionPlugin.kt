import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Feature modules: Android library + Compose, and only :core:* dependencies.
 * Features must never depend on each other; :app wires navigation.
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("luma.android.library")
        pluginManager.apply("luma.android.compose")
        dependencies {
            add("implementation", project(":core:model"))
            add("implementation", project(":core:common"))
            add("implementation", project(":core:designsystem"))
            add("implementation", project(":core:ui"))
            add("implementation", project(":core:data"))
            add("implementation", versionCatalog.findLibrary("androidx-core-ktx").get())
            add("implementation", versionCatalog.findLibrary("androidx-activity-compose").get())
        }
    }
}
