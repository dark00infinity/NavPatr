pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Local fixture used only to prove that the licence gate fails. See tools/licence-gate.
        if (providers.gradleProperty("licenceGateTest").isPresent) {
            maven(url = uri("tools/licence-gate/repo"))
        }
    }
}

rootProject.name = "navpatr"
include(
    ":app",
    ":core:designsystem",
    ":core:model",
    ":core:common",
    ":core:codec",
    ":core:crypto",
    ":core:protocol",
    ":core:data",
    ":mesh:ble",
)
