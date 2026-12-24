plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The accounts drawn with the kit: the rail's button with the player's face, the card of accounts it opens, the sign-in
// forms and the codes they ask for. Over the accounts API: who keeps the accounts is another module.
kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.compose.runtime)
    api(project(":kernel:widget-api"))
    implementation(project(":modules:accounts-api"))
    implementation(project(":modules:i18n-api"))
    // The rail its button stands in: how that marks an entry, and which one the person is in.
    implementation(project(":modules:rails-api"))
    // The player's face is read off the skin the wardrobe keeps.
    implementation(project(":modules:wardrobe-api"))
    implementation(project(":modules:raster-api"))
    implementation(project(":artifacts:raster-image"))
    // Where the window has no room for the card, the profile page is shown in its place.
    implementation(project(":pages:pages-api"))
    implementation(project(":pages:profile-page-api"))
    implementation(project(":ui:nx-ui"))
    implementation(project(":ui:ui-layers"))
    // The player as a figure.
    implementation(project(":engine:client-render3d"))
    implementation(libs.compose.foundation)
    // The kit's buttons still name Material's types in their parameters.
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)
    ksp(project(":kernel:widget-processor"))

    testImplementation(kotlin("test"))
    testImplementation(project(":ui:nx-ui-testing"))
    testImplementation(project(":look:colour-nx"))
    // The language module, which serves the module's own words to what the tests draw.
    testImplementation(project(":modules:i18n"))
    // The faces of the drawn accounts are read off pictures, and the card is drawn in another shape as well.
    testRuntimeOnly(project(":modules:raster-skia"))
    testImplementation(project(":look:shape-api"))
    testImplementation(project(":look:shape-rounded"))
    testImplementation(testFixtures(project(":host:toolkit-compose")))
    testImplementation(compose.desktop.currentOs)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The module's registry under a name of its own: two modules emitting the processor's default object would collide on
// the class path and one would lose its widgets.
ksp {
    arg("widgetRegistryPackage", "dev.hivens.accounts.nx.generated")
    arg("widgetRegistryName", "AccountsNxWidgetRegistry")
}
