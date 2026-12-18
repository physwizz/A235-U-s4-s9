plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.projectzest.player"
    compileSdk = 35

    // نفس مفتاح التوقيع بتاع باقي تطبيقات الريبو (من GitHub secrets). من غيره Gradle بيستخدم مفتاح debug العادي.
    val zestKs = System.getenv("ZEST_KEYSTORE_FILE")
    signingConfigs {
        if (zestKs != null && file(zestKs).exists()) {
            create("zest") {
                storeFile = file(zestKs)
                storePassword = System.getenv("ZEST_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZEST_KEY_ALIAS")
                keyPassword = System.getenv("ZEST_KEY_PASSWORD")
            }
        }
    }
    defaultConfig {
        applicationId = "com.projectzest.player"
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // بيزيد مع كل build في CI عشان النسخة الجديدة تتثبت فوق القديمة
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000) ?: 1
        // الإصدار بيتاخد من اسم الـ tag في الـ CI (zestlog-v1.8 => 1.8)، وبناء محلي بياخد القيمة الافتراضية
        versionName = System.getenv("ZEST_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.1"
    }
    buildTypes {
        getByName("debug") { signingConfigs.findByName("zest")?.let { signingConfig = it } }
        release {
            // لو مفيش مفتاح Zest (بناء محلي) نوقّع بمفتاح debug عشان الـ APK يتثبت ويتجرب
            signingConfig = signingConfigs.findByName("zest") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    // الـ lint: لو app/lint-baseline.xml موجود بيبقى صارم (أي مشكلة جديدة بتكسر الـ build، والقديمة في الـ baseline متتجاهلش).
    // من غيره بيطلّع تقرير بس. لإنشاء الـ baseline مرة واحدة: gradle :app:updateLintBaseline ثم commit للملف.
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
    implementation("androidx.compose.material:material-icons-extended")   // أيقونات القايمة (زي تطبيق الموقع)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    // Media3: ExoPlayer (gapless، shuffle order، audio focus) + MediaSession (أزرار القفل/البلوتوث/السماعة)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-extractor:1.5.1")   // قراءة ReplayGain من tags الملف
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.05.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
}
