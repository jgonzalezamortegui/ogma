pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Ogma"
include(":app")
include(":core:model", ":core:database", ":core:data", ":core:audio", ":core:transcription", ":core:designsystem")
include(":feature:record", ":feature:ideas")
