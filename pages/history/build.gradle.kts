import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The history module: keeps where the pages each composition showed have been, answers the
// keys :history-api names, hears of every page the pages module opens and brings older ones
// back, and steps back off what the interface may have crashed on. It brings its keys through
// the widget kernel's key contribution, the way a module jar does, so a document that does
// not name it has no history: its pages are shown with no way back. Compiled into the application for now and
// handed to the host as a CompiledModule. It knows the kernel and the two APIs and nothing
// of the launcher.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips
    // them. Set here, org.gradle.jvm.version matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.history"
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
        getByName("jvmMain").dependsOn(jvmSharedMain)
        getByName("androidMain").dependsOn(jvmSharedMain)

        getByName("jvmSharedMain") {
            dependencies {
                api(project(":pages:history-api"))
                api(project(":pages:pages-api"))
                api(project(":kernel:widget-api"))
                implementation(project(":modules:recovery-api"))
            }
        }

        getByName("jvmTest") {
            dependencies {
                // The pages module the history works on top of, as a composition has it.
                implementation(project(":pages:pages"))
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
