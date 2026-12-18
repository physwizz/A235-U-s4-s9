plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.projectzest.downloader"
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
        applicationId = "com.projectzest.downloader"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000) ?: 1
        versionName = System.getenv("ZEST_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // yt-dlp + Python + FFmpeg بيجوا كـ native libs لكل معمارية. كل معمارية بتطلع في APK لوحدها (splits تحت) عشان الحجم.
    }
    // APK لكل معمارية + APK شامل (universal) احتياطي. كلهم بنفس versionCode فتقدر تبدّل بينهم من غير مسح التطبيق.
    // ملحوظة: splits.abi مينفعش يتحط معاه ndk.abiFilters.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }
    buildTypes {
        getByName("debug") { signingConfigs.findByName("zest")?.let { signingConfig = it } }
        release {
            signingConfig = signingConfigs.findByName("zest") ?: signingConfigs.getByName("debug")
            // R8 (تصغير + تعتيم) بيتفعّل بـ ZEST_MINIFY=true (من CI: Run workflow ← minify). الافتراضي مقفول لأن مكتبة yt-dlp
            // بتستخدم reflection/Jackson ولازم تتجرّب على جهاز قبل ما يبقى هو الافتراضي: نزّل APK الـ minify وجرّب تحميل صوت وفيديو وتحويل mp3.
            // لما يثبت، اقلب الافتراضي لـ true هنا. القواعد في proguard-rules.pro، وملف mapping.txt بيتخزّن مع الـ APK لفك تتبّع الأعطال.
            val minify = System.getenv("ZEST_MINIFY") == "true"
            isMinifyEnabled = minify
            isShrinkResources = minify
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging {
        // لازم: مكتبات Python/FFmpeg بتتفك من الـ APK لمجلد التطبيق وبتتشغّل كـ executables.
        jniLibs {
            useLegacyPackaging = true
            // عشان الـ universal ميشيلش معماريات المحاكي
            excludes += listOf("**/x86/**", "**/x86_64/**")
        }
    }
    lint {
        abortOnError = System.getenv("ZEST_LINT_STRICT") == "true"
        // دايمًا متحدّد، عشان مهمة updateLintBaseline (workflow "Generate baselines") تعرف تكتب فين. لو الملف مش موجود الـ lint بيشتغل عادي.
        // AGP بيعتبر غياب ملف الـ baseline "baseline جديد اتعمل" وبيوقّف الـ build، فبنحدّده بس لو موجود أو لما نعمل updateLintBaseline.
        val baselineFile = file("lint-baseline.xml")
        if (baselineFile.exists() || gradle.startParameter.taskNames.any { it.contains("updateLintBaseline") }) baseline = baselineFile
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // محرّك التحميل: yt-dlp + FFmpeg جوّا التطبيق (نفس فكرة Seal وYTDLnis). التحقق من آخر نسخة: Maven Central io.github.junkfood02.youtubedl-android
    implementation("io.github.junkfood02.youtubedl-android:library:0.17.2")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.17.2")
    // aria2c كمحمّل خارجي اختياري (شريحة aria2c في الإعدادات). بيزوّد حجم الـ APK شوية
    implementation("io.github.junkfood02.youtubedl-android:aria2c:0.17.2")
    // المشغّل المدمج (صوت وفيديو + إشعار تحكم وتشغيل في الخلفية)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    // فحص الاشتراكات في الخلفية
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // قفل التطبيق بالبصمة (BiometricPrompt محتاج FragmentActivity)
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // بروفايل WebView منفصل للوضع الخاص (ProfileStore / WebViewCompat.setProfile) عشان الكوكيز ميتخلطوش مع التصفح العادي
    implementation("androidx.webkit:webkit:1.12.1")
    testImplementation("junit:junit:4.13.2")
    // اختبار إقلاع على جهاز/محاكي (src/androidTest): gradle :app:connectedDebugAndroidTest
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    // org.json الحقيقي لاختبارات النسخ الاحتياطي (الـ android.jar في اختبارات JVM فيه stubs بس)
    testImplementation("org.json:json:20240303")
}
