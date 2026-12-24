plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose.compiler)
}

// A worked example of a module that brings screen effects and no widgets, and not part of the
// launcher. It depends on the widget kernel, on Compose and on the decor module's API, which an
// effect is brought through, and draws through the Skia the launcher already runs on. The jar this produces is discovered from the widgets directory at
// boot, like any other module.
dependencies {
    api(project(":kernel:widget-model"))
    api(project(":kernel:widget-api"))
    implementation(project(":modules:decor-api"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)

    testImplementation(kotlin("test"))
    testImplementation(testFixtures(project(":host:toolkit-compose")))
    // The packaging test opens this module's own jar the way the launcher does.
    testImplementation(project(":kernel:widget-loader"))
}

tasks.test {
    useJUnitPlatform()
    // The packaging test reads this module's own jar, so it has to exist first.
    dependsOn(tasks.jar)
    systemProperty("nexira.test.moduleJar", tasks.jar.flatMap { it.archiveFile }.get().asFile.absolutePath)
}

tasks.jar {
    manifest {
        attributes(
            "Nexira-Widget-Api" to providers.gradleProperty("nexira.widgetApi").get(),
            "Nexira-Module-Id" to "screenfx",
            "Nexira-Module-Name" to "Screen effects",
            // The API its effects are brought through, which the loader checks the launcher's against.
            "Nexira-Module-Requires" to "nexira.decor=" + providers.gradleProperty("nexira.decorApi").get(),
        )
    }
}

// Drops the built jar where a running launcher will find it, which is the whole install procedure.
// Override the destination with -PwidgetsDir=... on platforms whose data directory is not the XDG one.
tasks.register<Copy>("installWidget") {
    group = "nexira"
    description = "Copy this module into the launcher's widgets directory"
    from(tasks.jar)
    into(
        providers.gradleProperty("widgetsDir").orElse(
            providers.systemProperty("user.home").map { "$it/.local/share/nexira/widgets" },
        ),
    )
}
