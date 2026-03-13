pluginManagement {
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
    }
}

rootProject.name = "SentinelSample"

// Include the Sentinel library as a sibling Gradle module via path reference.
// Note: includeBuild() (composite build) is not used because security-lib has no
// settings.gradle.kts of its own. The multi-project path approach achieves the
// same result: the library is a first-class project module, not a published artifact.
include(":app", ":security-lib")
project(":security-lib").projectDir = File("../security-lib")
