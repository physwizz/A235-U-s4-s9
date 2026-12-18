import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.projectzest.launcher"
    compileSdk = 35

    // مفتاح التوقيع (نفس مفتاح باقي تطبيقات الريبو)، بالترتيب: متغيرات بيئة ZEST_* (GitHub secrets) ← ملف keystore.properties محلي (مش بيترفع).
    // مفتاح debug مابقاش بديل للـ release: بناء الـ AAB/الـ APK الرسمي من غير مفتاح حقيقي بيفشل بدل ما يطلع ملف غير قابل للرفع على Play.
    val ksProps = Properties()
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { ksProps.load(it) }
    fun ksValue(env: String, key: String): String? = System.getenv(env)?.takeIf { it.isNotBlank() } ?: ksProps.getProperty(key)?.takeIf { it.isNotBlank() }
    val zestKs = ksValue("ZEST_KEYSTORE_FILE", "storeFile")
    signingConfigs {
        if (zestKs != null && (file(zestKs).exists() || rootProject.file(zestKs).exists())) {
            create("zest") {
                storeFile = if (file(zestKs).exists()) file(zestKs) else rootProject.file(zestKs)
                storePassword = ksValue("ZEST_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = ksValue("ZEST_KEY_ALIAS", "keyAlias")
                keyPassword = ksValue("ZEST_KEY_PASSWORD", "keyPassword")
            }
        }
    }
    defaultConfig {
        applicationId = "com.projectzest.launcher"
        minSdk = 24
        targetSdk = 35
        versionCode = System.getenv("ZEST_VERSION_CODE")?.toIntOrNull() ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000) ?: 1
        versionName = System.getenv("ZEST_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0"
    }
    buildTypes {
        getByName("debug") { signingConfigs.findByName("zest")?.let { signingConfig = it } }
        release {
            val zest = signingConfigs.findByName("zest")
            if (zest != null) signingConfig = zest
            else if (gradle.startParameter.taskNames.any { it.contains("bundleRelease", true) || it.contains("assembleRelease", true) || it.endsWith("publishRelease", true) }) {
                throw GradleException("مفيش مفتاح توقيع: حدّد ZEST_KEYSTORE_FILE وZEST_KEYSTORE_PASSWORD وZEST_KEY_ALIAS وZEST_KEY_PASSWORD، أو اعمل android-launcher/keystore.properties (راجع store/PLAY_CHECKLIST.md)")
            } else signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // نسخة قياس الأداء (Macrobenchmark / توليد Baseline Profile). بتتفعّل بس بـ -PzestProfile وبتبني زي الـ release من غير debug
        if (providers.gradleProperty("zestProfile").isPresent) {
            create("benchmark") {
                initWith(getByName("release"))
                signingConfig = signingConfigs.getByName("debug")
                matchingFallbacks += listOf("release")
                isDebuggable = false
            }
        }
    }
    // اللغة بتتبدّل جوه التطبيق (عربي/إنجليزي)، فمنفصلش موارد اللغات في الـ AAB عشان ما يتشالش حاجة من الجهاز
    bundle { language { enableSplit = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    lint {
        abortOnError = System.getenv("ZEST_LINT_STRICT") == "true"
        file("lint-baseline.xml").takeIf { it.exists() }?.let { baseline = it }
        checkReleaseBuilds = false
        htmlReport = true
        xmlReport = false
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // بيطبّق الـ Baseline Profile على التثبيت العادي (مش من Play بس)
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    testImplementation("junit:junit:4.13.2")
    // org.json الحقيقي لاختبارات الـ JVM (اللي في android.jar مجرد stubs)
    testImplementation("org.json:json:20240303")
}
