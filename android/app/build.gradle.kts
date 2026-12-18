plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.projectzest.admin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.projectzest.admin"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Change this if the site moves to another domain.
        buildConfigField("String", "ADMIN_URL", "\"https://projectzest.velytz.workers.dev/admin.html\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
}
