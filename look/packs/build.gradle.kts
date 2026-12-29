plugins {
    id("nexira.look")
}

// The packs that ship: the default pack, nexira, naming a provider family for each axis that exists.
// A pack is data and names providers by id, so this knows the manager's API and no axis or provider.
// Compiled into the application, and read by the manager.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":look:manager-api"))
    }
}

kotlin.sourceSets.named("jvmTest") {
    dependencies {
        implementation(project(":look:manager"))
        implementation(project(":look:colour-api"))
        implementation(project(":look:colour"))
        implementation(project(":look:motion-api"))
        implementation(project(":look:motion"))
        implementation(project(":look:shape-api"))
        implementation(project(":look:shape"))
        implementation(project(":look:stroke-api"))
        implementation(project(":look:stroke"))
        implementation(project(":look:surface-api"))
        implementation(project(":look:surface"))
        implementation(project(":look:timing-api"))
        implementation(project(":look:timing"))
        implementation(project(":look:feedback-api"))
        implementation(project(":look:feedback"))
        implementation(project(":look:type-api"))
        implementation(project(":look:type"))
        implementation(project(":look:icon-api"))
        implementation(project(":look:icon"))
        implementation(project(":look:cursor-api"))
        implementation(project(":look:cursor"))
        implementation(project(":look:sound-api"))
        implementation(project(":look:sound"))
        implementation(libs.compose.runtime)
    }
}
