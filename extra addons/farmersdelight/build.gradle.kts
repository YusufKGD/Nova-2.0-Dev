plugins {
    alias(novaLibs.plugins.kotlin)
    alias(novaLibs.plugins.nova)
}

group = "com.delightaddons.farmersdelight"
version = "2.5.8"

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
    name.set("FarmersDelight")
    version.set(project.version.toString())
    main.set("com.delightaddons.farmersdelight.FarmersDelight")
    description.set("Farmer's Delight models, blocks, and items ported to Nova 2.0.")
    authors.set(listOf("vectorwing", "DelightAddons"))
}

tasks.named("assemble") {
    dependsOn("addonJar")
}
