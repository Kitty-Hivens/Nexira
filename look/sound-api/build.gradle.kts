plugins {
    id("nexira.look")
}

// The sound axis of the look: the sound a widget makes, asked by what just happened under the person's hand, a
// press, a page turned, a letter typed, answered by a provider with a clip of the sound API. A provider may leave a
// role alone, and nothing is heard for it. When no provider is chosen for the axis nothing is heard at all. It knows
// no provider and no design system, only the manager's API it registers through and the sound API it plays through.
// Its version is nexira.lookSoundApi in gradle.properties.
look {
    api()
}

kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":look:manager-api"))
        api(project(":modules:sound-api"))
        implementation(libs.compose.runtime)
    }
}
