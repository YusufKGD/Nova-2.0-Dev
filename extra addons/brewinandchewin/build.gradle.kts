import xyz.xenondevs.novagradle.task.PluginDependency

plugins {
    alias(novaLibs.plugins.kotlin)
    alias(novaLibs.plugins.nova)
}

group = "com.delightaddons.brewinandchewin"
version = "4.5.0"

repositories {
    mavenLocal()
    mavenCentral()
    maven("https://repo.xenondevs.xyz/releases/")
    maven("https://repo.papermc.io/repository/maven-public/")
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xname-based-destructuring=complete"
        )
    }
}

dependencies {
    implementation(novaLibs.nova)
}

addon {
    name.set("BrewinAndChewin")
    version.set(project.version.toString())
    main.set("com.delightaddons.brewinandchewin.BrewinAndChewin")
    description.set("Brewin' and Chewin' models, blocks, and items ported to Nova 2.0.")
    authors.set(listOf("umpaz", "DelightAddons"))
    dependency("FarmersDelight", load = PluginDependency.Load.BEFORE, required = true, joinClasspath = false)
}

tasks.named("assemble") {
    dependsOn("addonJar")
}
