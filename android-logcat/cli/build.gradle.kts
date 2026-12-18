plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin { jvmToolchain(17) }

// بنعيد استخدام ملفات التحليل الصافية (من غير أندرويد) من مجلد app
sourceSets.named("main") {
    kotlin.srcDir("../app/src/main/java")
    kotlin.include("**/Analyzer.kt", "**/Model.kt", "**/Retrace.kt", "**/Elf.kt", "**/Redact.kt", "**/Report.kt",
        "**/Arrange.kt", "**/Correlate.kt", "**/Sepolicy.kt", "**/Bugreport.kt", "**/Exports.kt", "**/Cli.kt", "**/I18n.kt", "**/Format.kt")
}

application { mainClass.set("com.projectzest.log.cli.CliKt") }
