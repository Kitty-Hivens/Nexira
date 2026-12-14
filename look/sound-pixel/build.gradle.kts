plugins {
    id("nexira.look")
}

// The pixel provider of the sound axis: the blips, chirps and swishes of an old game console, made in code from
// square waves and noise when the provider opens, so there is no recording to ship and none to license. It has no
// settings and no keys. Brought in by the look manager when the person's choice names pixel for sound.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        api(project(":look:sound-api"))
        implementation(libs.compose.runtime)
    }
}
