pluginManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        gradlePluginPortal()
        maven("https://repo.xenondevs.xyz/releases/")
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        maven("https://repo.xenondevs.xyz/releases/")
        maven("https://repo.papermc.io/repository/maven-public/")
    }
    versionCatalogs {
        create("novaLibs") {
            from("xyz.xenondevs.nova:catalog:0.25.0-alpha.10")
        }
    }
}

rootProject.name = "DelightAddons"

include("farmersdelight", "rusticdelight", "brewinandchewin")
