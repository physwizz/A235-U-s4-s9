# تجهيز Zest Launcher لـ Google Play

## 1) مفتاح الرفع (مرة واحدة)
```
keytool -genkeypair -v -keystore zest-upload.jks -alias zest -keyalg RSA -keysize 4096 -validity 10000
```
- احتفظ بالملف والباسوردات في مكان آمن (لو ضاع بتحتاج تطلب من Play إعادة تعيين مفتاح الرفع).
- محلياً: اعمل `android-launcher/keystore.properties` (مش بيترفع، متضاف في .gitignore):
  ```
  storeFile=/path/zest-upload.jks
  storePassword=...
  keyAlias=zest
  keyPassword=...
  ```
- في GitHub: secrets بالأسماء `KEYSTORE_BASE64` (الملف بـ base64) و`KEYSTORE_PASSWORD` و`KEY_ALIAS` و`KEY_PASSWORD` (نفس الموجودة أصلاً لـ launcher-apk.yml).
- بناء الـ release من غير مفتاح بيفشل عمداً (مابقاش بيرجع لمفتاح debug).

## 2) البناء
- محلياً: `gradle :app:bundleRelease` ← `app/build/outputs/bundle/release/app-release.aab`
- على GitHub: شغّل workflow "Zest Launcher Release" (يدوي، بيطلّع AAB وملف mapping.txt كـ artifact).
- ارفع `mapping.txt` على Play Console (App bundle explorer ← Deobfuscation) مع كل إصدار.
- `versionCode` بيتحدد من `ZEST_VERSION_CODE` أو رقم تشغيل GitHub + 1000، ولازم يزيد مع كل رفع.

## 3) نصوص المتجر
فولدر `store/ar` و`store/en-US` (العنوان ≤ 30 حرف، الوصف القصير ≤ 80، الكامل ≤ 4000، ملاحظات الإصدار ≤ 500). اللغة الافتراضية اختارها من Play Console.

## 4) إعلانات Play Console (دول اللي بتتراجع)
- **Data safety**: مفيش بيانات بتتجمع ولا بتتشارك؛ التطبيق مالوش صلاحية INTERNET. البيانات (الإعدادات، الفولدرات، سجل البحث لو فعّلته) بتفضل على الجهاز.
- **Privacy policy**: لازم رابط عام. النص جاهز في `store/privacy-policy.md`، انشره (GitHub Pages مثلاً) وحط الرابط.
- **Content rating**: استبيان IARC، مفيش محتوى حساس (الفئة غالباً "للجميع").
- **Category**: Personalization. **Contains ads**: لأ.
- **Target audience**: 18+ أو "عام" من غير موجّه للأطفال.

### تبريرات الصلاحيات الحساسة
| الصلاحية | الاستخدام | ملاحظة Play |
|---|---|---|
| `REQUEST_DELETE_PACKAGES` | إزالة تطبيق من القايمة الطويلة، والمستخدم بيأكد من النظام | بتتطلب إعلان استخدام |
| `PACKAGE_USAGE_STATS` | وقت الشاشة في كارت Zest، المستخدم بيفعّله بنفسه من Usage Access | بتتطلب إعلان استخدام |
| `READ_CONTACTS` | بحث أسماء جهات الاتصال، اختياري ومقفول لحد ما المستخدم يفعّله | بتتطلب إعلان + نص إفصاح |
| Notification listener (`DotsService`) | نقاط الإشعارات على الأيقونات، من غير تخزين ولا إرسال | الإفصاح الظاهر مطلوب |
| Accessibility (`LockService`) | قفل الشاشة بدبل تاب (`GLOBAL_ACTION_LOCK_SCREEN`)، من غير قراءة محتوى | **أخطر نقطة**: انظر تحت |
| `EXPAND_STATUS_BAR` | سحب الإشعارات بالسحب لتحت | عادية |
| `SET_ALARM` | مؤقت من البحث | عادية |

### تحذير: خدمة إمكانية الوصول
Play بتتشدد في استخدام Accessibility API لغير ذوي الاحتياجات. الخدمة هنا فاضية (`canRetrieveWindowContent=false` ومفيش أحداث)، وده في صالحنا، لكن في احتمال حقيقي للرفض أو طلب مستندات. لو اترفض:
1. شيل `LockService` والإيماءة `G_LOCK` من نسخة Play (وسيبها في نسخة GitHub)، أو
2. حوّلها لنسخة flavor منفصلة.
جهّز فيديو قصير بيوضّح الإفصاح داخل التطبيق قبل ما تفعّل الخدمة.

## 5) الصور المطلوبة (مش متولّدة هنا)
- أيقونة 512×512، وصورة مميزة 1024×500
- لقطات شاشة هاتف (٢ على الأقل، ويفضّل ٤-٨) بالعربي والإنجليزي: الرئيسية Liquid، القايمة، الإعدادات/الثيمات، الفولدر

## 6) قبل أول رفع
- اختبار داخلي (Internal testing) على جهاز حقيقي أندرويد ١٢+ و١٣+: خصوصاً بلور الأسطح، البصمة، الثيمات.
- شغّل `gradle -PzestProfile :macrobenchmark:connectedBenchmarkAndroidTest` وقارن النتايج، وحدّث الـ Baseline Profile.
- `targetSdk` الحالي 35: تأكد من متطلب Play الأحدث وقت الرفع.
