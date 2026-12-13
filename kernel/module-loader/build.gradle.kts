plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Reading modules out of artifacts and resolving who provides what. It knows nothing of widgets, windows or anything
// else a module might be for: a contract is a name, a provider is a module that provides it, and binding one to the
// other is the whole job.
//
// Separate from :widget-loader, which loads widget modules into the widget kernel and knows all about them. This one
// is what the kernel itself would be loaded BY.
//
// Declares no manifest of its own, although every module it reads has one: a loader is not loaded. A jar here
// carrying one would turn up in its own listing and be resolved among the modules it exists to resolve.
dependencies {
    api(project(":kernel:module-model"))

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(27)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Where HostLayerGraphTest looks for real artifacts. Absent, it does nothing, so CI never needs them built.
    providers.systemProperty("nexira.modules").orNull?.let { systemProperty("nexira.modules", it) }
}
