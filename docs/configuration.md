# Configuration, secrets, backups & deployment

Moved out of the root `README.md` (unchanged text). Back to [README](../README.md).

## المتغيرات والـ Secrets
| الاسم | نوع | مطلوب | الاستخدام |
|---|---|---|---|
| `ADMIN_PASSWORD` | Secret | ✔ | كلمة سر الأدمن |
| `VAPID_SUBJECT` | Secret | ✔ | `mailto:` لإشعارات الويب |
| `TG_TOKEN` | Secret | للبوت | توكن بوت تيليجرام |
| `SESSION_SECRET` | Secret | مستحسن | مفتاح تشفير جلسات الأدمن (32 حرف عشوائي+). لو مش موجود بيتشتق من `ADMIN_PASSWORD` |
| `TG_OWNER` | متغير | مستحسن | رقم حسابك في تيليجرام |
| `SITE_URL` | متغير | لو غيّرت الدومين | الدومين الوحيد المسموح له في CORS والشات (لو مش موجود بيتستخدم `DEFAULT_SITE` في `zestest/origins.js`) |
| `PEER_BOT` / `SCAN_BUDGET` | متغير | اختياري | حسب `bot.js` |
| `BACKUP` | R2 binding | اختياري | نسخة يومية (شوف تحت) |
| `BACKUP_KEY` | Secret | مطلوب عند تفعيل R2 backup | مفتاح مستقل عشوائي بطول 32 حرفًا على الأقل لتشفير النسخ بـ AES-256-GCM. لا يُشتق من كلمة مرور الأدمن، والنسخ تتوقف إذا كان غائبًا. |
| `BACKUP_KEY_PREVIOUS` | Secret مؤقت | عند تدوير المفتاح فقط | المفتاح السابق للقراءة/الاستعادة فقط؛ لا يُستخدم لتشفير نسخ جديدة. احتفظ به حتى تتأكد من انتهاء فترة الاحتفاظ بالنسخ القديمة. |
| `REQUIRE_SECRETS` | متغير | **متعلّق (commented) في** `zestest/wrangler.jsonc` — فعّله بعد ما تضيف `SESSION_SECRET` | لو `1`: الدخول بيتقفل لحد ما تضيف `SESSION_SECRET` (بدل ما يتشتق من كلمة السر). من غيره، الـ cron بيبعتلك تنبيه تيليجرام لو `SESSION_SECRET` أو `ADMIN_PASSWORD` ضعيفين أو `BACKUP_KEY` ناقص |
| `LOGIN_LIMITER` | Rate limit | يتضاف من `wrangler.jsonc` | 10 محاولات دخول/دقيقة لكل IP |
| `SESSION_SECRET_PREV` | Secret | مؤقت | المفتاح القديم وقت تدوير `SESSION_SECRET` (شوف «تدوير الأسرار») |
| `MAX_SESSIONS` | متغير | اختياري | أقصى عدد جلسات أدمن مفتوحة مع بعض (الافتراضي 10). تسجيل دخول جديد فوق الحد بيقفل أقدم جلسة |
| `REQUIRE_2FA` | متغير | اختياري | لو `1`: المالك يقدر يدخل بس اللوحة مبتشتغلش (`403 2fa_setup_required`) لحد ما يفعّل الـ 2FA. فعّل الـ 2FA الأول وبعدين شغّل المتغير |
| `AI_USER_DAILY` | متغير | اختياري | حد يومي لكل شخص على شات الـ AI في البوت (مثلًا `30`). من غيره مفيش حد. بيتعدّ في ذاكرة الـ Worker فهو حد تقريبي |
| `TURNSTILE_SECRET` | Secret | اختياري | بيشغّل فحص Cloudflare Turnstile على نموذج الاقتراحات (شوف «Turnstile») |

## جلسات الأدمن (جديد)
- الدخول بيرجّع توكن عشوائي، والسيرفر هو اللي بيحتفظ بالجلسة في KV: لا شايل كلمة السر ولا مفتاحه مشتق منها لوحده.
- الجلسة بتنتهي بعد 15 دقيقة خمول، ومهما اشتغلت بتنتهي بعد 8 ساعات بالكتير.
- زرار «خروج» بيلغي الجلسة فعليًا، وزرار «خروج من كل الأجهزة» (للمالك بس) بيلغي كل الجلسات.
- أول نشر بيطلّع الكل من الجلسات القديمة مرة واحدة.

## تدوير الأسرار (Rotation)
- **`SESSION_SECRET`**: ضع القيمة **القديمة** في `SESSION_SECRET_PREV` والجديدة في `SESSION_SECRET` (`npx wrangler secret put ...` لكل واحد) وانشر. القديم لسه بيتفتح بيه (سر الـ 2FA وجلسات الفريق ومفتاح VAPID)، والجديد هو اللي بيتشفّر بيه من دلوقتي. أول إرسال Push يعيد تشفير مفتاح VAPID بالجديد. بعد 8 ساعات (عمر الجلسة الأقصى) عطّل الـ 2FA وفعّله تاني (عشان يتشفّر بالمفتاح الجديد)، وبعدين `npx wrangler secret delete SESSION_SECRET_PREV`.
- **`ADMIN_PASSWORD`**: تغييره بيقفل كل جلسات المالك فورًا. أكواد الفريق (team) مش بتتأثر.
- **`TG_TOKEN`**: `/revoke` من BotFather، وبعدين `npx wrangler secret put TG_TOKEN`.
- **تدوير `BACKUP_KEY`**: أنشئ مفتاحًا عشوائيًا جديدًا (32+ حرفًا)، وانقل المفتاح الحالي إلى `BACKUP_KEY_PREVIOUS` ثم اضبط الجديد في `BACKUP_KEY`. النسخ الجديدة تُشفّر بالمفتاح الجديد، ويمكن استعادة النسخ القديمة بالمفتاح السابق. احتفظ بالمفتاح السابق حتى تنتهي مدة الاحتفاظ بالنسخ القديمة؛ بعدها احذفه. لا تسجل المفاتيح في Git أو Logs.
- **سلامة النسخ**: AES-256-GCM يتحقق من سلامة وتوثيق محتوى النسخة أثناء فك التشفير. فشل المفتاح أو العبث بالملف يمنع الاستعادة. لا تُفعّل استعادة تلقائية مباشرة إلى KV؛ افحص النسخة أولًا باستخدام `--verify` أو `--list` ثم راجع ملف bulk قبل رفعه يدويًا.
- **تشفير KV**: Cloudflare يدير التشفير أثناء النقل والتخزين لخدمة KV؛ هذا ليس تشفيرًا تطبيقيًا لكل قيمة بمفتاح يملكه المشروع. البيانات الحساسة داخل KV تظل خاضعة لصلاحيات Cloudflare ومفاتيح الحساب. النسخ الاحتياطية في R2 مشفرة على مستوى التطبيق.
- **مفاتيح VAPID** (إشعارات الويب): المفتاح الخاص بيتخزن مشفّرًا في KV باسم `vapid:v3` باستخدام `SESSION_SECRET` (أو `ADMIN_PASSWORD` كبديل قديم). أول استخدام بيحوّل تلقائيًا السجل القديم `vapid:v2` من النص الصريح إلى المشفّر ويحذفه. بعد تدوير `SESSION_SECRET`، أول إرسال Push بيفك بالمفتاح السابق ويعيد التشفير بالمفتاح الحالي. تغيير مفتاح VAPID يدويًا يوقف الاشتراكات الحالية؛ لا تعمله إلا لو المفتاح اتسرّب.

## سجل أفعال الأدمن
- كل تغيير ناجح (POST/PUT/PATCH/DELETE على `/admin/*`) بيتسجّل في KV (`admin:audit`، آخر 200): الوقت والـ method والمسار (الـ ids بتتحوّل لـ `:id`) والدولة. مفيش body ولا توكن ولا IP.
- القراءة: `GET /admin/audit` (للمالك بس، بنفس توكن الجلسة). الدخول الفاشل ليه سجل لوحده (`login:last`) فمبيملّاش السجل.

## Turnstile على نموذج الاقتراحات (اختياري)
1. اعمل Widget في لوحة Cloudflare (Turnstile) وخد الـ Site key والـ Secret key.
2. `npx wrangler secret put TURNSTILE_SECRET` (من جوّه `zestest/`).
3. حط الـ Site key في `config.js` → `TURNSTILE_SITEKEY`.
4. في `_headers` ضيف `https://challenges.cloudflare.com` في `script-src` و`connect-src`، وضيف `frame-src https://challenges.cloudflare.com` (حسب توثيق Cloudflare؛ جرّبها في المتصفح بعد النشر).
5. اعمل `python3 tools/build.py --bump` وانشر.
- من غير `TURNSTILE_SECRET` مفيش أي فحص (زي ما كان). لو الفحص شغّال والتوكن ناقص أو غلط الرد `400 captcha failed` (الفحص بيفشل مقفول: لو Cloudflare مش متاح الاقتراح بيتقفل).
- ملاحظة: الاقتراحات اللي بتتخزن أوفلاين (طابور IndexedDB) مفيهاش توكن، فهتترفض لما تتبعت وقت ما الفحص شغّال.

## تحسينات v125 (ملاحظات تشغيل)
- **إشعارات الويب**: `sendPush` (في `zestest/parts/push.js`) بيعيد المحاولة مرتين (0.4 ث ثم 1.2 ث، ويحترم `Retry-After` لحد 3 ث) على 429 / 5xx / خطأ شبكة. `POST /admin/notify` بيرجّع `{sent, gone, failed}`: الـ `gone` (404/410) بيتمسح من KV، والـ `failed` بيتسيب.
- **مسح كاش الصفحات العامة**: `POST /admin/cache/purge` (أي جلسة أدمن) بيمسح كاش `/roms` و`/latest` و`/site` في الـ data center اللي رد. أي تغيير أدمن بيمسحه لوحده، فده للحالات اليدوية بس. (مفيش زرار في اللوحة لسه: محتاج مفاتيح ترجمة في `i18n/admin/*.json`.)
- **تنبيه `ALLOW_RAW_AUTH`**: لو شغّال، الـ cron بيبعتلك تنبيه تيليجرام خاص (مش في `/health` العام، عشان ميعلنش الضعف لأي حد).
- **كاش الترجمة**: ترجمة منشورات القناة بتتخزن 7 أيام (`trc:<hash>` في KV)، فنفس النص مبيستهلكش AI تاني. المفاتيح دي مش بتدخل في النسخة الاحتياطية.
- **نصوص البوت**: بقت ملف لكل لغة في `zestest/parts/bot/lang/<code>.js` (نفس المفاتيح في الكل). `tests/v125.test.mjs` بيتأكد إن كل لغة فيها كل المفاتيح ونفس الـ `{placeholders}`.
- **Lighthouse**: `.github/workflows/lighthouse.yml` بيفشل لو أي درجة تحت الحد (الأداء 80، والباقي 90؛ بتتغير من `env` فوق). بيشتغل يدوي وكل اثنين. مبيوقفش النشر.
- **فحص الاسترجاع**: `.github/workflows/backup-restore-check.yml` كل اثنين بيجرّب إن ملف باكاب طالع من الكود بيتقرا بـ `tools/restore-backup.mjs` من سطر الأوامر.

## الأجهزة وقايمة التحديثات (v132)
- **إشعارات حسب الجهاز**: الزائر بيختار موديله من قايمة الإصدارات (أو من `changelog.html`)، والموديل بيتبعت مع الاشتراك. `/admin/notify` بياخد `release` (id) أو `device` اختياري، وبيرجّع `skipped` لمّا يتخطى موبايلات تانية. إصدار اسمه أو وصفه مفيهوش موديل (مثلًا `SM-A235F`) بيتبعت للكل. اكتب الموديل في اسم الإصدار أو الوصف عشان الفلتر يشتغل.
- **`GET /latest?device=A235F`**: آخر إصدار لموديل معيّن.
- **`GET /ota/A235F`** (أو `/ota/A235F.json`): قايمة بصيغة LineageOS Updater. `url` فيها رابط `/dl/<id>` (بيتعدّ). محتاج تطبيق Updater جوّه الروم يشاور على `https://<الـ Worker>/ota/<MODEL>`. الافتراضي الإصدارات المستقرة بس؛ `?channel=beta` بيضيف اللي اسمه فيه `beta`/`alpha`/`rc`/`test`/`canary`.
- **`changelog.html#r-<id>`**: رابط ثابت لإصدار واحد. **`?lang=ar`** في أي رابط بيفتح الموقع بالعربي (أو أي لغة من الـ 9).

## مصدر التحميلات و«آخر تحديث» (v134)
- **`?ref=`**: أي لينك تنشره بصيغة `https://<الـ Worker>/dl/<id>?ref=telegram` بيتسجّل في عدّاد شهري لكل مصدر (بيتعدّ مرة لكل IP كل 10 دقايق، زي عدّاد التحميلات). الأسماء المسموحة: `telegram` `site` `xda` `github` `youtube` `facebook` `twitter` `reddit` `whatsapp` `discord`. أي اسم تاني بيتحسب `other`، ومن غير `ref` بيتحسب `direct`. بوت تيليجرام والموقع بيضيفوا `ref` لوحدهم (`telegram` و`site`). العدّادات في الـ Durable Object (من غير كتابة KV) فمش داخلة في النسخة الاحتياطية.
- **القراءة**: `GET /admin/dl-refs?months=3` (للمالك) بيرجّع `{months, counts, totals}`، وفي لوحة الويب سطر 📊 تحت رسم التحميلات.
- **«Last updated» في صفحة التثبيت**: التاريخ بيتكتب لوحده في `python3 tools/build.py --bump` ولما `install.html` نفسها تتغيّر بس (البصمة في `.build-hashes.json`). لو عدّلتها من غير `--bump` الفحص بيفشل.

## فحص بعد النشر
`python3 tools/smoke.py` بيعمل طلبات GET بس على الموقع والـ Worker الحيّين (العناوين من `config.js`) ويطبع ✅/❌ لكل فحص. شغّله بعد كل `npm run deploy`. لو `/ota` طلع فاضي، اكتب الموديل (`SM-A235F`) في اسم الإصدار أو وصفه.

## نسخة احتياطية يومية على R2 (اختياري)
1. أنشئ مفتاحًا مستقلًا واحفظه في مدير كلمات المرور: `openssl rand -base64 48` ثم `npx wrangler secret put BACKUP_KEY` (الصق الناتج).
2. `npx wrangler r2 bucket create zest-backups`
3. في `zestest/wrangler.jsonc` شيل `//` من سطر `r2_buckets`.
4. `cd zestest && npx wrangler deploy`
بيتحفظ ملف واحد في اليوم (`backup/zest-YYYY-MM-DD.json`) وآخر 14 بس. الملف **مشفّر** (AES-256-GCM)، وفيه مفتاح VAPID وعناوين المشتركين، فسيب الـ bucket خاص برضه. النسخة لا تُنشر لو تعداد KV غير مكتمل، أو تجاوز 20,000 مفتاح دائم، أو اختفى مفتاح أثناء القراءة؛ وبيتم فك تشفير النسخة والتحقق منها قبل رفعها إلى R2. فحص الاستعادة يراجع إصدار التنسيق وعدد المفاتيح وحدود الحجم قبل تجهيز ملف الرفع.
الاسترجاع:
```
npx wrangler r2 object get zest-backups/backup/zest-2026-12-02.json --file backup.json
BACKUP_KEY='...' node tools/restore-backup.mjs backup.json --verify  # تحقق من المفتاح والسلامة وعدد المفاتيح
BACKUP_KEY='...' node tools/restore-backup.mjs backup.json --list     # أسماء المفاتيح بس، للمعاينة
BACKUP_KEY='...' node tools/restore-backup.mjs backup.json > kv.json
# أثناء تدوير المفتاح: أضف BACKUP_KEY_PREVIOUS='old-key' للاستعادة
# النسخ القديمة غير المشفرة فقط: أضف --allow-legacy-plain بعد مراجعتها خارج الإنتاج
npx wrangler kv bulk put kv.json --namespace-id <ZEST namespace id>
```
مفيش حاجة بتتمسح: المفاتيح الموجودة بتتكتب فوقها، والباقي بيفضل زي ما هو.

## خطوط محلية
`python3 tools/self-host-fonts.py` (محتاج إنترنت) بينقل خطوط Google لنفس الدومين ويشيل Google من الـ CSP.

## أمان: ملاحظات
- `_headers`: `sw.js` و`config.js` فيهم `! Cache-Control` عمدًا (Cloudflare بيدمج الهيدرز المتكررة، فمن غيره الملفين يبقوا `immutable` سنة).
- الـ CSP مفيهوش `unsafe-inline` لا في `script-src` ولا في `style-src`. ممنوع `<style>` أو `style="..."` في HTML أو في نص بيتولّد بـ `innerHTML`: حط الأنماط في ملف `.css` (أو كلاس في `style.css`). تعديل `el.style.x = ...` من JS مسموح.
- `security.txt` بينتهي في 2027-12-01: جدّده قبلها.

## النشر
كل الـ Workers بقت Worker واحد: `zestest` (الأساس + أوامر `/stats` و`/latest` والسلة + بوت تيليجرام + الشات).
1. `cd zestest && npx wrangler deploy` (أول مرة لازم `zestchat` القديم يكون لسه موجود عشان رسايل الشات تتنقل).
2. `npx wrangler deploy` من الفولدر الرئيسي (الموقع).
3. من لوحة الأدمن دوس «ربط تيليجرام» وابعت `/menu` للبوت.

## رجوع لنسخة قديمة (Rollback)
لو نشرت نسخة باظت:
```
cd zestest && npx wrangler deployments list     # آخر النشرات (الـ Worker)
cd zestest && npx wrangler rollback             # يرجع للنشرة اللي قبلها (أو: rollback <VERSION_ID>)
npx wrangler deployments list && npx wrangler rollback    # نفس الكلام للموقع (من الفولدر الرئيسي)
```
- الـ rollback بيرجّع **الكود** بس: بيانات KV وR2 والـ Durable Objects مبتتغيرش.
- لو النسخة القديمة محتاجة bindings أو migrations للـ Durable Objects مختلفة، الرجوع ممكن يترفض (راجع وثائق Cloudflare).
- بعد ما ترجع تأكد بـ `GET /version` (الـ Worker) إن الرقم هو اللي تقصده.

## نقاط عامة مفيدة
- `GET /version` بيرجّع `{worker, version}`: رقم الـ build (نفس `?v=` بتاع الموقع وقت آخر `--bump`، وبيتولّد في `zestest/version.js`).
- `/roms` و`/latest` و`/site` بيرجعوا `ETag`، ولو الزائر بعت `If-None-Match` بيرجعله `304` من غير جسم.
- أي `429` من الـ rate limit بيرجع `Retry-After: 60`. (قفل الدخول/2FA `too many attempts` من غيره لأن مدته مش ثابتة.)
