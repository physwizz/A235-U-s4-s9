import java.io.File
import java.net.URI

// the site's ?v= number (one folder above this project)
val siteVersion: String = Regex("""style\.css\?v=(\d+)""").find(File(rootProject.projectDir.parentFile, "index.html").takeIf { it.exists() }?.readText() ?: "")
    ?.groupValues?.get(1) ?: "1"

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.projectzest.site"
    compileSdk = 35


    // Fixed signing key (GitHub secrets -> env vars). Every build signed with the SAME key can be installed over the previous one.
    // Without the secrets (local builds) Gradle falls back to its normal debug key.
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
        applicationId = "com.projectzest.site"
        minSdk = 23
        // phones only (no x86 emulator libraries): a smaller APK
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        targetSdk = 35
        // always grows: 1000 + the GitHub run number (CI), else the site's ?v= number (local build)
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000)) ?: siteVersion.toInt()
        versionName = "2.$siteVersion"
        // Change these if the site / Worker move to another domain (see tools/set-domain.py).
        val siteUrl = "https://projectzest.velytz.workers.dev"
        buildConfigField("String", "SITE_URL", "\"$siteUrl\"")
        // the host of SITE_URL: links to the site's pages open in the app (intent filter in AndroidManifest.xml)
        manifestPlaceholders["siteHost"] = URI(siteUrl).host
        buildConfigField("String", "API_URL", "\"https://zestest.velytz.workers.dev\"")
        buildConfigField("String", "WS_URL", "\"wss://zestest.velytz.workers.dev/ws\"")
        buildConfigField("String", "DEFAULT_DEVICE", "\"A235F\"")
    }
    buildTypes {
        getByName("debug") { signingConfigs.findByName("zest")?.let { signingConfig = it } }
        release { signingConfigs.findByName("zest")?.let { signingConfig = it } }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.core:core-ktx:1.13.1")
    // installs the baseline profile (src/main/baseline-prof.txt) on first run, also for APKs installed outside Play
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3") // QR codes (share a build)

    // unit tests (app/src/test): the Android org.json is only a stub on the JVM, so the real library is added for them
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// only for recording the baseline profile (-PzileProfile): release-like, not minified, also runs on an x86_64 emulator
if (project.hasProperty("zileProfile")) {
    android {
        buildTypes.create("benchmark") {
            initWith(buildTypes.getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            ndk { abiFilters += "x86_64" }
        }
    }
}
