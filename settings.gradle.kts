rootProject.name = "distributed-transaction"

include(
    ":server:monolithic",
    ":server:msa:order",
    ":server:msa:product",
    ":server:msa:point",
    ":server:msa-2pc:order",
    ":server:msa-2pc:product",
    ":server:msa-2pc:point",
    ":common-module:common",
    ":common-module:common-redis-lock",
    ":common-module:common-optimistic-lock-retry",
    ":common-module:common-2pc-xa",
    ":common-module:common-test"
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

makeProjectDir(rootProject, "subprojects")

fun makeProjectDir(project: ProjectDescriptor, group: String) {
    project.children.forEach {
        println("$group -> ${it.name}")

        it.projectDir = file("$group/${it.name}")
        makeProjectDir(it, "$group/${it.name}")
    }
}