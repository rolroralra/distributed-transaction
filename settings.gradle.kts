rootProject.name = "distributed-transaction"

include(
    ":monolithic",
    ":order",
    ":product",
    ":point",
    ":common",
    ":common-lock"
)

pluginManagement {
    repositories {
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
include("untitled")
include("common-lock")