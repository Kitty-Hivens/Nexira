import dev.hivens.android.launcherApi
import dev.hivens.android.launcherLint
import dev.hivens.notices.ThirdPartyTask
import dev.hivens.notices.thirdPartyNotices
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose.compiler)
}

/**
 * The version code, from the time of the commit in minutes.
 *
 * Android installs an update only over a lower code. The commit count cannot give
 * that: dev and stable have different histories, so a release cut on stable would
 * count fewer commits than a nightly cut from dev before it. Time grows on both.
 */
fun commitMinutes(providers: ProviderFactory): Int = try {
    providers.exec { commandLine("git", "log", "-1", "--format=%ct") }
        .standardOutput.asText.get().trim().toLong().div(60).toInt()
} catch (e: Exception) {
    // On CI the code reaches players, and a code of 1 would sit below every build
    // already installed, so Android would refuse the update without a word.
    if (providers.environmentVariable("CI").orNull == "true") {
        throw GradleException("Could not read the commit time for the version code", e)
    }
    println("Git commit time lookup failed: ${e.message}")
    1
}

// The release key comes in through the environment, as CI hands it over from the
// repository's secrets. Without it the release APK is built unsigned.
val releaseKeystore: String? = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull

android {
    namespace = "dev.hivens.nexira"
    // The same API the library modules compile against, and the app targets 37.
    compileSdk { launcherApi(providers) }

    defaultConfig {
        applicationId = "dev.hivens.nexira"
        minSdk = 31
        targetSdk = 37
        versionCode = commitMinutes(providers)
        versionName = project.version.toString()
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // So an emulator can run it. There is no Android emulator for a Linux arm64 host, so the machine
            // that checks the launcher starts runs x86_64, and an APK with no matching ABI is refused at the
            // install. The release keeps arm64 alone: the JDK and the LWJGL natives a game needs are built for
            // that one ABI, so an x86_64 build is a launcher whose interface runs and whose game cannot.
            ndk {
                abiFilters += "x86_64"
            }
        }
    }

    // The shim that starts the game's JVM in this process. The NDK is the one the JDK
    // itself was built with, so both ends of the call agree on the C library.
    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        ndkBuild {
            path = file("src/main/jni/Android.mk")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }

    // The IDE's Compose Preview builds its resource APK through the unit tests of the variant it
    // previews, and AGP refuses to create that task where the unit tests leave the resources out.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    // Every module writes its own declaration to one path, which is how a loader reads it off a jar on
    // disk. An APK merges the java resources of every dependency into one tree, so two modules on the
    // Android runtime classpath are two files at that one path and the merge refuses them, which is what
    // took the release APK down when the recovery module brought the opener contract in beside the
    // clipboard one. Dropping them is not a workaround: nothing on Android reads a manifest. The modules a
    // phone has are compiled in, and `Modules` reads a manifest out of a directory or a zip on disk, which
    // an APK's own classpath is not. Keeping one of the two instead would be worse than keeping neither,
    // since the application would then carry one module's identity as though it were its own.
    packaging {
        resources {
            excludes += "META-INF/nexira-module.properties"
            // Every module compiled in names itself in a file of this name, and the APK has one for all of them.
            merges += "META-INF/nexira/compiled-module"
        }
    }

    // The libraries lint themselves, see the root build: this covers the app's own code.
    lint { launcherLint(rootDir) }
}

// What the phone's application ships from others and the licenses it is under, read off each variant's own runtime
// class path, for the page of licenses. See ThirdPartyTask.
androidComponents {
    onVariants { variant ->
        val notices = thirdPartyNotices(
            variant.runtimeConfiguration.name,
            "thirdPartyNotices" + variant.name.replaceFirstChar(Char::uppercase),
            artifactType = "android-classes-jar",
        )
        variant.sources.resources?.addGeneratedSourceDirectory(notices, ThirdPartyTask::into)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
        // The phone declares its part of the host's services through the kernel's host plumbing.
        optIn.add("dev.hivens.services.HostApi")
    }
}

dependencies {
    implementation(project(":artifacts:transfers"))
    implementation(project(":modules:player-api"))
    implementation(project(":kernel:scope"))
    implementation(project(":modules:system-api"))
    implementation(project(":engine:launch"))
    implementation(project(":engine:client-core"))
    implementation(project(":engine:client-launcher"))
    implementation(project(":apps:legacy-app"))
    implementation(project(":modules:app-files-api"))
    // The Xodus probe opens the store itself, and the app brings it only at run time through the shell.
    debugImplementation(project(":modules:pack-store-xodus"))
    // The vault probe keeps an account the way the accounts module does.
    debugImplementation(project(":modules:accounts"))
    implementation(libs.libvault.android)
    implementation(libs.touchcontroller.proxy.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.activity.compose)
    implementation(libs.filekit.dialogs.compose)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)

    implementation(libs.media3.session)
    implementation(libs.kotlinx.coroutines.android)
    // The kernel's services, which the phone declares its host part through.
    implementation(project(":kernel:services"))
    implementation(libs.slf4j.api)
    // The probe wants the shared code's own logging in logcat: slf4j has no binding on
    // Android, and this one writes to System.err, which logcat carries.
    implementation(libs.slf4j.simple)

    // Local tests on the JVM, for what the activity does that needs no device. The
    // JUnit 4 flavour, the runner the Android plugin's unit tests use.
    testImplementation(kotlin("test-junit"))
}

// What the phone carries, one jar or folder of classes a line, for scripts/android-links.py: it looks up there every call a module compiled
// once for every platform makes.
tasks.register("writeClasspath") {
    val jars = configurations.named("debugRuntimeClasspath").map { classpath ->
        classpath.incoming.artifactView { attributes { attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar") } }.files
    }
    val own = tasks.named("compileDebugKotlin").map { it.outputs.files }
    val into = layout.buildDirectory.file("classpath.txt")
    inputs.files(jars, own)
    outputs.file(into)
    doLast { into.get().asFile.writeText((own.get() + jars.get()).joinToString("\n")) }
}
