import dev.hivens.android.launcherApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

// What is installed in a pack's folder, read from the archives themselves: a mod's manifests, its icon, what it
// provides and requires, and what of that is missing. Apart from pack-content, which whoever only moves files needs
// without a picture codec and a database behind it.
kotlin {
    // KMP modules don't apply the `java` plugin, so the root's toolchain pin skips them. Set here, org.gradle.jvm.version
    // matches the JDK 25 modules.
    jvmToolchain(25)

    jvm()
    android {
        namespace = "dev.hivens.pack.scan"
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
                api(project(":engine:pack-content"))
                // The database a scan is kept in, which the caller opens.
                api(project(":artifacts:xodus"))
                // Reading a mod's icon to bound its size before the scan keeps it.
                implementation(project(":modules:raster-api"))
                implementation(project(":artifacts:files"))
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.slf4j.api)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.slf4j.simple)
                // The desktop raster codec, so the icon bound is tested against a real one, with the Skia natives it
                // needs where Compose is not there to bring them.
                runtimeOnly(project(":modules:raster-skia"))
                runtimeOnly(libs.skiko.awt)
                runtimeOnly(libs.skiko.awt.runtime)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
