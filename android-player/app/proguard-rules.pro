# Zest Player: التطبيق مبيستخدمش reflection ولا مكتبات serialization، فالقواعد الافتراضية كفاية.
# بنحتفظ بأرقام الأسطر عشان الـ stack traces بتاعة التطبيق نفسه تبقى مفهومة (وتتفك بـ mapping.txt).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# org.json جزء من النظام ومش محتاج حاجة. الـ Services/Receivers/Tile بتتسجّل في الـ Manifest فـ AGP بيحتفظ بيها لوحده.
