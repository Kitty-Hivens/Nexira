plugins {
    id("nexira.module")
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.buildconfig)
}

// Who Mottie is, for the desktop and the systems under it. An assembly brings this or Nexira's own answer, never both.
dependencies {
    api(project(":modules:app-information-api"))
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

buildConfig {
    packageName("dev.hivens.mottie.information")
    useKotlinOutput { internalVisibility = true }
    buildConfigField("String", "VERSION", "\"${project.version}\"")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("mottie.desktopEntry", rootProject.file("apps/mottie-desktop/mottie.desktop").absolutePath)
}

module {
    id = "nexira.app.information.mottie"
    provides("nexira.app.information" to "1.0")
}
