plugins {
    id("com.android.application") version "8.8.2" apply false
    id("com.android.test") version "8.8.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" apply false
}

// Reproducible builds (F-Droid / IzzyOnDroid): every resolved version is pinned in a gradle.lockfile next to each module.
// Create or refresh the lockfiles with:  gradle :app:dependencies --write-locks   (then commit the *.lockfile files)
// Until the lockfiles exist, Gradle resolves as before; once they exist, a version that is not in them fails the build.
allprojects {
    dependencyLocking {
        lockAllConfigurations()
    }
}
