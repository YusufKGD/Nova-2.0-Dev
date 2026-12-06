plugins {
    alias(novaLibs.plugins.kotlin)
    alias(novaLibs.plugins.nova)
}

group = "com.example.novashowcase"
version = "1.0.0"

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
    name.set("NovaShowcase")
    version.set(project.version.toString())
    main.set("com.example.novashowcase.NovaShowcase")
    description.set("Example Nova 2.0 addon showcasing custom stairs, slabs, fences, walls, doors, trapdoors, redstone blocks, projectiles, and custom tridents.")
    authors.set(listOf("NovaShowcase"))
}

tasks.named("assemble") {
    dependsOn("addonJar")
}
