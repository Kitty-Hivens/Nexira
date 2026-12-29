import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

// Leaf design-system module (NxUI). Holds tokens, primitives and surfaces that the
// rest of the UI builds on. Depends in-tree on ui-layers, which draws nothing, and on
// the contracts of the look's axes, whose answers it draws from, and on the language's
// contract for the one menu whose items no caller names. app depends on it one-way.
// No application/packaging here and no client-core: this is the bottom of the UI graph.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

group = "hivens"

// Repositories live in settings.gradle.kts (FAIL_ON_PROJECT_REPOS); no block here.

kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin
    // (java-plugin modules only) skips them; set it here so org.gradle.jvm.version
    // matches the JDK 25 leaf modules instead of falling back to the daemon JVM.
    jvmToolchain(25)
    jvm("desktop")
    android {
        namespace = "dev.hivens.nx.ui"
        compileSdk { launcherApi(providers) }
        minSdk = 31
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    sourceSets {
        val jvmSharedMain = create("jvmSharedMain") {
            dependsOn(getByName("commonMain"))
        }
        getByName("desktopMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("jvmSharedMain") {
            dependencies {
                // Where popups, tooltips and dialogs stand and what closes them. This
                // module draws them and asks ui-layers to place them.
                implementation(project(":ui:ui-layers"))
                // What a module is at run time, which this library declares itself as: it owns no
                // subject and still has an id and a version, because what it publishes carries behaviour.
                api(project(":kernel:module-model"))
                api(project(":kernel:module-api"))
                // What every colour here is read from: the colour axis's answers, provided by
                // whatever answers the axis around the composition, and its base answers outside any.
                api(project(":look:colour-api"))
                // What every movement here is read from: the motion axis's answers, the same way.
                api(project(":look:motion-api"))
                // What every corner here is read from: the shape axis's answers, the same way.
                api(project(":look:shape-api"))
                // What every edge, mark and rule here is drawn by: the stroke axis's answers, the same way.
                api(project(":look:stroke-api"))
                // What every plane here is made of: the surface axis's answers, the same way.
                api(project(":look:surface-api"))
                // How long what is transient waits here: the timing axis's answers, the same way.
                api(project(":look:timing-api"))
                // How everything here answers a pointer, the keyboard and a press: the feedback axis's answers.
                api(project(":look:feedback-api"))
                // The faces every text here is drawn in: the type axis's answers, the same way.
                api(project(":look:type-api"))
                // The library every icon here is drawn from: the icon axis's answers, the same way.
                api(project(":look:icon-api"))
                // The pointer over everything here: the cursor axis's answers, the same way.
                api(project(":look:cursor-api"))
                // The sound of a press, a step and an opening: the sound axis's answers, the same way.
                api(project(":look:sound-api"))
                // Where a preview or a test finds what draws it beyond what this module answers.
                implementation(project(":look:preview-api"))
                // The language the menu of a text field is in, whose items foundation makes and no caller names.
                implementation(project(":modules:i18n-api"))
            }
        }

        getByName("commonMain") {
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                // The @Preview annotation the IDE draws components from. Annotation only.
                implementation(libs.compose.ui.tooling.preview)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.androidx.graphics.shapes)
                // Release notes and other short Markdown the kit draws at the size of the panel it sits in.
                implementation(libs.multiplatform.markdown.m3)
                // A picture at an address, which the kit draws over its placeholder. Coil's own Skiko is
                // excluded so Compose stays the one source of it, see app for the same exclusion.
                val coilCoord = "io.coil-kt.coil3"
                val coilV     = libs.versions.coil.get()
                implementation("$coilCoord:coil-compose:$coilV") { exclude(group = "org.jetbrains.skiko") }
            }
        }

        getByName("desktopTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                // nx's answers, which the tests hold the components to.
                implementation(project(":look:motion-nx"))
                implementation(project(":look:shape-rounded"))
                implementation(project(":look:stroke-nx"))
                implementation(project(":look:surface-nx"))
                implementation(project(":look:timing-nx"))
                implementation(project(":look:feedback-nx"))
                implementation(project(":look:type-nx"))
                // What draws the previews and the tests, which this module answers no axis for itself.
                implementation(project(":ui:nx-ui-testing"))
                implementation(libs.material.color.utilities)
            }
        }
    }
}

// What the IDE draws a @Preview with on the Android side. On this module's own runtime class
// path only, so it reaches neither the published artifact nor the app.
dependencies {
    "androidRuntimeClasspath"(libs.compose.ui.tooling)
    // The same for what draws the IDE's previews.
    "androidRuntimeClasspath"(project(":look:preview"))
}

// jvmTarget is also forced project-wide by the root subprojects {} block; set it
// explicitly here too, matching app, so the module is correct in isolation.
tasks.withType<KotlinJvmCompile>().matching { !it.name.contains("Android") }.configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

tasks.withType<Test>().configureEach {
    // What a module build stamps into its manifest, for the test that holds it equal to NxUi.VERSION.
    systemProperty("nexira.nxUiApi", providers.gradleProperty("nexira.nxUiApi").get())
}
