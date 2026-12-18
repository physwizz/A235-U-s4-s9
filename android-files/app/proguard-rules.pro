# Nothing extra needed: the app only uses AndroidX/Compose (they ship consumer rules).

# archive browser (commons-compress optional codecs we do not use)
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn javax.annotation.**

# Shizuku: ShizukuBridge.run() calls the private Shizuku.newProcess by reflection
-keep class rikka.shizuku.Shizuku { *; }
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }

# commons-compress 1.26: optional codecs / helpers we do not ship
-dontwarn org.apache.commons.codec.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.lang3.**
-dontwarn org.objectweb.asm.**
