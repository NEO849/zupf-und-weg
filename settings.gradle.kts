// Zentrale Projekt-Einstellungen. Hier werden die Plugin- und Abhaengigkeits-Quellen
// festgelegt (Google fuer Android, Maven-Central fuer alles andere).
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    // FAIL_ON_PROJECT_REPOS: verhindert, dass einzelne Module heimlich andere
    // Quellen benutzen – so bleibt der Build nachvollziehbar.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ZupfUndWeg"
include(":app")
