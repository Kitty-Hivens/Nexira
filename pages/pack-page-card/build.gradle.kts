plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.ksp)
}

// A style of a pack's page: the banner as a card with the launch on it, the names of the sections on a plate of their
// own and the section on another. What the page is made of, and all it does, is
// another module's, reached through :pages:pack-page-api alone.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":kernel:widget-api"))
    implementation(project(":pages:pack-page-api"))
    implementation(project(":modules:accounts-api"))
    implementation(project(":pages:pack-ui-kit"))
    implementation(project(":modules:packs-api"))
    // The builds a waiting update leads to.
    implementation(project(":pages:pages-api"))
    implementation(project(":pages:pack-versions-page-api"))
    implementation(project(":modules:i18n-api"))
    // The banner's video, which the media module plays where one is brought in.
    implementation(project(":modules:media-api"))
    implementation(project(":ui:nx-ui"))
    implementation(project(":ui:ui-layers"))
    implementation(libs.compose.foundation)
    // The kit's buttons still name Material's types in their parameters.
    implementation(libs.compose.material3)
    // A pack's banner, drawn by the image loader the host sets up.
    implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") { exclude(group = "org.jetbrains.skiko") }
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.pack.page.card.generated")
    arg("widgetRegistryName", "PackPageCardWidgetRegistry")
}
