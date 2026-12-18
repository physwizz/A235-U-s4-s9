pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "ZestLauncher"
include(":app")
// وحدة توليد الـ Baseline Profile: بتتضمّن بس لما تشغّل Gradle بـ -PzestProfile (مش جزء من البناء العادي)
if (providers.gradleProperty("zestProfile").isPresent) include(":macrobenchmark")
