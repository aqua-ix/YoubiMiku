pluginManagement {
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "YoubiMiku"
include(":companion:core", ":companion:chat")
include(":providers:cloudflare")
include(":companion:ui")
include(":apps:android")
include(":companion:database")
include(":companion:progress")
