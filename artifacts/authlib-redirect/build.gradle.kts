plugins {
    alias(libs.plugins.kotlin.jvm)
}

// For writing a sign-in provider whose service stands in for Mojang's sessions: the agent that points the game's authlib at
// it, made of typed values and with its jar. A library beside the provider API and no part of it, since only a provider
// of that kind has a use for it, and a build has the agent where one of its providers depends on this.
kotlin {
    jvmToolchain(25)
}

// The agent has a manifest of its own and is loaded into the game and never here, so it is a resource and no dependency.
evaluationDependsOn(":artifacts:authlib-agent")
val bundleAgent = tasks.register<Sync>("bundleAgent") {
    from(project(":artifacts:authlib-agent").tasks.named("jar")) {
        rename { "authlib-agent.jar" }
        into("dev/hivens/authlib/redirect")
    }
    into(layout.buildDirectory.dir("generated/agent"))
}
sourceSets.named("main") { resources.srcDir(bundleAgent) }

dependencies {
    // api: an agent of the game is what this hands out.
    api(project(":modules:account-provider-api"))

    testImplementation(kotlin("test"))
    // What is written here is read by the agent itself.
    testImplementation(project(":artifacts:authlib-agent"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
