plugins {
    alias(libs.plugins.kotlin.jvm)
}

// The report of a crash and the bundle a person sends with one: what goes into them, what is taken out of them, and the
// issue they are sent with.
kotlin {
    jvmToolchain(25)
}

dependencies {
    api(project(":modules:diagnostics-api"))
    api(project(":kernel:module-api"))
    api(project(":kernel:services"))
    // What the bundle is shown, opened and copied with, and what the window is drawn by, all the kernel's own keys.
    implementation(project(":kernel:widget-api"))
    implementation(project(":modules:i18n-api"))
    implementation(project(":modules:system-api"))
    implementation(project(":modules:app-files-api"))
    implementation(project(":modules:app-information-api"))
    implementation(project(":artifacts:action-ring"))
    implementation(project(":artifacts:files"))
    implementation(project(":artifacts:machine"))
    implementation(project(":artifacts:redaction"))
    // Which integrations recovery switched off, which the launcher's settings keep.
    implementation(project(":engine:client-core"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)

    testImplementation(kotlin("test"))
    // Who this application is: what a report names, answered the way an assembly answers it.
    testRuntimeOnly(project(":modules:app-information"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
