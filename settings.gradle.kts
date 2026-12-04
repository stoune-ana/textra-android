pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        // Tesseract (reconnaissance de l'arabe)
        maven { url = uri("https://jitpack.io") }
    }
}
rootProject.name = "Textra"
include(":app")
