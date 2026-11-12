pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/") {
            content {
                includeGroup("io.papermc.paper")
                includeGroup("dev.folia")
                includeGroup("com.velocitypowered")
                includeGroup("net.md-5")
                includeModule("com.mojang", "brigadier")
            }
        }
    }
}

rootProject.name = "CreatorCore"

include(
    ":core",
    ":platforms:fabric", ":platforms:paper", ":platforms:velocity",
    ":examples:fabric-example", ":examples:paper-example", ":examples:folia-example", ":examples:velocity-example",
    ":examples:donation-example",
)
