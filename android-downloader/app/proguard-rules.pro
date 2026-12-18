# بيتطبّق لما ZEST_MINIFY=true (شوف app/build.gradle.kts). غير مجرّب على جهاز لحد دلوقتي: جرّب قبل ما تعتمده.

# مكتبة yt-dlp: بتفك Python/FFmpeg وبتقرا JSON بـ Jackson بالـ reflection
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-dontwarn com.fasterxml.jackson.**
-dontwarn java.beans.**
-dontwarn javax.xml.stream.**
-dontwarn org.w3c.dom.bootstrap.**

# Commons IO/Compress اللي المكتبة بتستخدمها لفك الملفات
-dontwarn org.apache.commons.**
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }

# الخدمات والويدجت والمشغّل بتتحمّل بالاسم من الـ manifest (aapt بيحفظها لوحده)، والـ WorkManager workers بتتحفظ من قواعده.
# أسماء الـ enums بتتخزّن كنص في السجل والنسخ الاحتياطي (Kind.valueOf / Status.valueOf)، فنثبّتها حتى لو R8 غيّر أسماء الحقول.
-keepclassmembers enum com.projectzest.downloader.** { *; }

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
