plugins {
    id("nexira.look")
}

// The nx provider of the sound axis: dry and quiet sounds, made in code when they are first asked for, so there is no
// recording to ship and none to license.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        api(project(":look:sound-api"))
        implementation(libs.compose.runtime)
    }
}
