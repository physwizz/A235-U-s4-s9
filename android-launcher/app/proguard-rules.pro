# Zest Launcher: مفيش reflection على كلاسات التطبيق ولا serialization. الخدمات والـ Activity بيحافظ عليها aapt من الـ Manifest تلقائياً.
# بنحتفظ بأرقام الأسطر عشان أي stack trace يتفك بـ mapping.txt (ارفعه على Play Console مع كل إصدار).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# تحسين أشد: دمج الكلاسات وفتح الوصول، وتغيير أسماء الباكدجات
-allowaccessmodification
-repackageclasses ''
-optimizationpasses 5

# شيل لوجات التشخيص من نسخة الـ release
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# كلاسات ويدجت/خدمات بيناديها النظام بالاسم (احتياط، aapt بيغطيها أصلاً)
-keep class com.projectzest.launcher.DotsService { *; }
-keep class com.projectzest.launcher.LockService { *; }

# مفيش تحذيرات من مكتبات مش بنستخدمها
-dontwarn org.json.**
