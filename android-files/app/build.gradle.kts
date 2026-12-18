import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// run: gradle :app:assembleRelease -PzileReports
if (project.hasProperty("zileReports")) {
    composeCompiler {
        reportsDestination.set(layout.buildDirectory.dir("compose_reports"))
        metricsDestination.set(layout.buildDirectory.dir("compose_reports"))
    }
}

android {
    namespace = "com.projectzest.files"
    compileSdk = 35

    // Same signing secrets as the other Zest apps (GitHub secrets -> env vars).
    // Without them (local builds) Gradle falls back to its normal debug key.
    val zestKs = System.getenv("ZEST_KEYSTORE_FILE")
    signingConfigs {
        if (zestKs != null && File(zestKs).exists()) {
            create("zest") {
                storeFile = File(zestKs)
                storePassword = System.getenv("ZEST_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZEST_KEY_ALIAS")
                keyPassword = System.getenv("ZEST_KEY_PASSWORD")
            }
        }
    }

    defaultConfig {
        applicationId = "com.projectzest.files"
        minSdk = 23
        targetSdk = 35
        // only the languages of the app itself (the libraries ship dozens of unused ones)
        resourceConfigurations += listOf("en", "ar")
        // always grows on CI: 1000 + the GitHub run number
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000)) ?: 1
        versionName = "1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        getByName("debug") { signingConfigs.findByName("zest")?.let { signingConfig = it } }
        release {
            signingConfigs.findByName("zest")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // only for recording the baseline profile (-PzileProfile): release-like, not minified, also runs on an x86_64 emulator
    if (project.hasProperty("zileProfile")) {
        buildTypes.create("benchmark") {
            initWith(buildTypes.getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            ndk { abiFilters += "x86_64" }
        }
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    // F-Droid / IzzyOnDroid: no Google-encrypted dependency blob in the APK signing block (it makes the build non-reproducible)
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.core:core-ktx:1.13.1")
    // installs the baseline profile (src/main/baseline-prof.txt) on first run, also for APKs installed outside Play
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // scheduled Organize / Deep clean (ScheduledClean.kt)
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // in-app archive browsing: 7z, tar.bz2 / tar.xz
    // 1.26.x has the fixes for the 2023-24 advisories (hangs and huge allocations on broken tar / 7z / dump archives).
    // It uses java.nio.file, which Android below 8 only has through core library desugaring (enabled below).
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.9")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.2")
    // QR code for "Move to a new phone" (encoder only, no camera)
    implementation("com.google.zxing:core:3.5.3")
    // Shizuku: Android/data and Android/obb without root (adb-level shell through the Shizuku app)
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // unit tests (plain JVM): ./gradlew :app:testDebugUnitTest
    testImplementation("junit:junit:4.13.2")
    // android.jar only has stubs of org.json, so the tests use the real library
    testImplementation("org.json:json:20240303")

    // on-device UI smoke tests (src/androidTest): ./gradlew :app:connectedDebugAndroidTest
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    // debug builds only: reports leaked Activities / Services / ViewModels (FloatMonService, the tile services, FilesViewModel)
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")
}
