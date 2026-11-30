pluginManagement {
    // Official repositories only. Artifact checksums are enforced by
    // gradle/verification-metadata.xml.
    repositories {
        listOf(
            "https://dl.google.com/dl/android/maven2",
            "https://repo.maven.apache.org/maven2",
            "https://plugins.gradle.org/m2",
        ).forEach { maven(it) }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        listOf(
            "https://dl.google.com/dl/android/maven2",
            "https://repo.maven.apache.org/maven2",
        ).forEach { maven(it) }
    }
}

rootProject.name = "Cirrus"
include(":app")
