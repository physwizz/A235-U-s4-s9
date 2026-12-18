pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Zile"
include(":app")
// recorder for the baseline profile, left out of normal builds
if (providers.gradleProperty("zileProfile").isPresent) include(":baselineprofile")
